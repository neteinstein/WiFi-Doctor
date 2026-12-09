package org.neteinstein.wifidoctor.core.data.router.http

import java.io.ByteArrayOutputStream
import java.net.URLEncoder
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import org.neteinstein.wifidoctor.core.model.RouterError
import org.neteinstein.wifidoctor.core.model.RouterScheme

/** An HTTP request to the router: [target] is the path and query, such as `/cgi/json-req`. */
internal class RouterHttpRequest(
    val method: String,
    val target: String,
    val headers: List<Pair<String, String>> = emptyList(),
    val body: ByteArray = ByteArray(0),
)

internal class RouterHttpResponse(val statusCode: Int, val headers: List<Pair<String, String>>, val body: ByteArray) {
    val bodyText: String get() = String(body, Charsets.UTF_8)

    fun header(name: String): String? = headers.firstOrNull { it.first.equals(name, ignoreCase = true) }?.second

    fun headers(name: String): List<String> = headers.filter { it.first.equals(name, ignoreCase = true) }.map { it.second }
}

/**
 * A minimal HTTP/1.1 client for one router, at one fixed address: it never follows redirects or
 * talks to any other host. It keeps one connection open between requests, which some firmware
 * requires (Huawei ONTs bind the login token to the TCP connection it was issued on), keeps the
 * router's cookies in memory, and reopens the connection once if the router closed an idle one.
 *
 * HTTP over a raw socket, like the router's own web page: Android's network security policy (rightly)
 * blocks `HttpURLConnection` from cleartext, and most home routers serve their admin page over plain
 * HTTP on the local network. Over [RouterScheme.HTTPS] the router's self-signed certificate is pinned:
 * [pinnedSha256] when given, otherwise the first one seen, for every later connection of this client.
 */
internal class RouterHttpClient(
    private val sockets: RouterSocketFactory,
    val address: String,
    val scheme: RouterScheme = RouterScheme.HTTP,
    val port: Int = scheme.defaultPort,
    pinnedSha256: String? = null,
    private val timeoutMillis: Long = DEFAULT_TIMEOUT_MILLIS,
    private val maxResponseBytes: Int = DEFAULT_MAX_RESPONSE_BYTES,
) {
    /** The router's certificate fingerprint this client trusts (HTTPS only): pinned, or seen on the first connection. */
    var certificateSha256: String? = pinnedSha256.takeIf { scheme == RouterScheme.HTTPS }
        private set

    /** Whether a connection was refused because the router presented another certificate. */
    var certificateMismatch: Boolean = false
        private set

    /** Whether the last request failed because no connection could be opened at all (as opposed to a bad or late answer). */
    var wasUnreachable: Boolean = false
        private set

    private val mutex = Mutex()
    private val cookies = linkedMapOf<String, String>()
    private var socket: RouterSocket? = null
    private var reader: HttpResponseReader? = null

    suspend fun get(target: String, headers: List<Pair<String, String>> = emptyList()): RouterHttpResponse? =
        execute(RouterHttpRequest("GET", target, headers))

    /**
     * POSTs an `application/x-www-form-urlencoded` body. [retry] is whether the request may be sent
     * again on a fresh connection when the kept one turns out to be closed; turn it off for requests
     * bound to the connection.
     */
    suspend fun postForm(
        target: String,
        fields: List<Pair<String, String>>,
        headers: List<Pair<String, String>> = emptyList(),
        retry: Boolean = true,
    ): RouterHttpResponse? {
        val body = fields.joinToString("&") { (name, value) -> "${formEncode(name)}=${formEncode(value)}" }
        return post(target, body.toByteArray(Charsets.UTF_8), FORM_CONTENT_TYPE, headers, retry)
    }

    suspend fun post(
        target: String,
        body: ByteArray,
        contentType: String?,
        headers: List<Pair<String, String>> = emptyList(),
        retry: Boolean = true,
    ): RouterHttpResponse? {
        val allHeaders = if (contentType != null) headers + ("Content-Type" to contentType) else headers
        return execute(RouterHttpRequest("POST", target, allHeaders, body), retry)
    }

    /** Sends [request] and reads its response, or returns `null` when the router could not be reached or answered badly. */
    suspend fun execute(request: RouterHttpRequest, retry: Boolean = true): RouterHttpResponse? = mutex.withLock {
        val reused = socket != null
        val first = withTimeoutOrNull(timeoutMillis) { exchange(request) }
        if (first != null) return@withLock first
        closeConnection()
        if (!reused || !retry || certificateMismatch) return@withLock null
        withTimeoutOrNull(timeoutMillis) { exchange(request) }.also { if (it == null) closeConnection() }
    }

    fun cookie(name: String): String? = cookies[name]

    fun setCookie(name: String, value: String) {
        cookies[name] = value
    }

    fun clearCookies() = cookies.clear()

    /** The error a `null` response stands for. */
    fun failure(): RouterError = when {
        certificateMismatch -> RouterError.CERTIFICATE_CHANGED
        else -> RouterError.UNREACHABLE
    }

    /** Closes the kept connection; the next request opens a new one. */
    fun close() = closeConnection()

    private suspend fun exchange(request: RouterHttpRequest): RouterHttpResponse? {
        wasUnreachable = false
        val connection = socket ?: open() ?: return null
        if (!connection.write(encode(request))) return null
        val read = reader?.read(expectBody = request.method != "HEAD") ?: return null
        read.response.headers("Set-Cookie").forEach(::storeCookie)
        if (!read.keepAlive) closeConnection()
        return read.response
    }

    private suspend fun open(): RouterSocket? {
        if (certificateMismatch) return null
        val tls = if (scheme == RouterScheme.HTTPS) RouterTls(certificateSha256) else null
        val connection = sockets.connect(address, port, tls)
        wasUnreachable = connection == RouterConnection.Unreachable
        val opened = when (connection) {
            is RouterConnection.Open -> connection.socket

            RouterConnection.CertificateMismatch -> {
                certificateMismatch = true
                return null
            }

            RouterConnection.Unreachable -> return null
        }
        if (tls != null) {
            val presented = opened.certificateSha256
            // Checked here too, so a factory that forgot to enforce the pin still never gets a request through.
            if (presented == null || (certificateSha256 != null && !presented.equals(certificateSha256, ignoreCase = true))) {
                opened.close()
                certificateMismatch = true
                return null
            }
            certificateSha256 = presented.lowercase()
        }
        socket = opened
        reader = HttpResponseReader(opened, maxResponseBytes)
        return opened
    }

    private fun encode(request: RouterHttpRequest): ByteArray {
        val host = if (port == scheme.defaultPort) address else "$address:$port"
        val lines = buildList {
            add("${request.method} ${request.target} HTTP/1.1")
            add("Host: $host")
            add("User-Agent: $USER_AGENT")
            add("Accept: */*")
            add("Connection: keep-alive")
            if (cookies.isNotEmpty()) add("Cookie: " + cookies.entries.joinToString("; ") { "${it.key}=${it.value}" })
            request.headers.forEach { (name, value) -> add("$name: $value") }
            if (request.method == "POST" || request.body.isNotEmpty()) add("Content-Length: ${request.body.size}")
        }
        val head = (lines.joinToString("\r\n") + "\r\n\r\n").toByteArray(Charsets.ISO_8859_1)
        return ByteArrayOutputStream(head.size + request.body.size).apply {
            write(head)
            write(request.body)
        }.toByteArray()
    }

    /** `name=value; Path=/; HttpOnly` → keeps `name=value`; a cookie set to an empty value is dropped. */
    private fun storeCookie(header: String) {
        val pair = header.substringBefore(';')
        val name = pair.substringBefore('=', missingDelimiterValue = "").trim()
        if (name.isEmpty()) return
        val value = pair.substringAfter('=').trim()
        if (value.isEmpty()) cookies.remove(name) else cookies[name] = value
    }

    private fun closeConnection() {
        socket?.close()
        socket = null
        reader = null
    }

    companion object {
        const val DEFAULT_TIMEOUT_MILLIS = 15_000L

        /** Generous for a page of client lists, small enough that a misbehaving device cannot exhaust memory. */
        const val DEFAULT_MAX_RESPONSE_BYTES = 4 * 1_024 * 1_024
        const val FORM_CONTENT_TYPE = "application/x-www-form-urlencoded"
        private const val USER_AGENT = "Mozilla/5.0 (Linux; Android) WiFiDoctor"

        /** `application/x-www-form-urlencoded`, as browsers and Python's `urlencode` write it (spaces as `+`). */
        fun formEncode(value: String): String = URLEncoder.encode(value, "UTF-8")
    }
}
