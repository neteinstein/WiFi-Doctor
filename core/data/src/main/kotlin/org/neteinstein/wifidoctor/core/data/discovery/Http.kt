package org.neteinstein.wifidoctor.core.data.discovery

import java.io.ByteArrayOutputStream
import java.net.URI
import java.net.URISyntaxException
import org.neteinstein.wifidoctor.core.model.ipv4ToInt

/**
 * A plain `http://` URL whose host is an IPv4 address. UPnP descriptions are fetched over a raw
 * socket rather than `HttpURLConnection`, which Android's default network security policy forbids
 * for cleartext HTTP, and which would follow redirects off the local network.
 */
internal data class HttpUrl(val host: String, val port: Int, val target: String) {
    override fun toString(): String = "http://$host:$port$target"

    companion object {
        private const val DEFAULT_PORT = 80
        private const val MAX_PORT = 65_535

        /** `null` for anything but `http://<IPv4 address>[:port]/…`: host names would need a DNS lookup. */
        fun parse(url: String): HttpUrl? {
            val uri = try {
                URI(url.trim())
            } catch (_: URISyntaxException) {
                return null
            }
            if (!uri.scheme.equals("http", ignoreCase = true)) return null
            val host = uri.host?.takeIf { ipv4ToInt(it) != null } ?: return null
            val port = if (uri.port == -1) DEFAULT_PORT else uri.port
            if (port !in 1..MAX_PORT) return null
            val path = uri.rawPath?.takeIf { it.isNotEmpty() } ?: "/"
            val target = path + (uri.rawQuery?.let { "?$it" } ?: "")
            if (target.any { it <= ' ' || it.code >= DELETE }) return null
            return HttpUrl(host, port, target)
        }

        private const val DELETE = 0x7F
    }
}

internal class HttpResponse(val statusCode: Int, val headers: Map<String, String>, val body: ByteArray) {
    val bodyText: String get() = String(body, Charsets.UTF_8)
}

internal object Http {
    /** An HTTP/1.0 GET, so the server closes the connection when done and never chunks the body. */
    fun getRequest(url: HttpUrl): ByteArray = listOf(
        "GET ${url.target} HTTP/1.0",
        "Host: ${url.host}:${url.port}",
        "Accept: text/xml, application/xml, */*",
        "Connection: close",
        "",
        "",
    ).joinToString("\r\n").toByteArray(Charsets.US_ASCII)

    /** Status, headers and body of a (possibly truncated) response, or `null` if it is not HTTP. */
    fun parseResponse(bytes: ByteArray): HttpResponse? {
        val headerEnd = indexOf(bytes, CRLF_CRLF).let { if (it >= 0) it to CRLF_CRLF.size else indexOf(bytes, LF_LF) to LF_LF.size }
        if (headerEnd.first < 0) return null
        val lines = String(bytes, 0, headerEnd.first, Charsets.ISO_8859_1).split('\n').map { it.trimEnd('\r') }
        val status = lines.first().split(' ').filter { it.isNotEmpty() }
        if (status.size < 2 || !status[0].startsWith("HTTP/", ignoreCase = true)) return null
        val statusCode = status[1].toIntOrNull() ?: return null
        val headers = parseHeaders(lines.drop(1))
        var body = bytes.copyOfRange(headerEnd.first + headerEnd.second, bytes.size)
        if (headers["transfer-encoding"]?.contains("chunked", ignoreCase = true) == true) body = dechunk(body)
        headers["content-length"]?.toIntOrNull()?.takeIf { it in 0 until body.size }?.let { body = body.copyOf(it) }
        return HttpResponse(statusCode, headers, body)
    }

    /** Joins the chunks of a chunked body, keeping what arrived before a truncation or a malformed size line. */
    private fun dechunk(body: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        var position = 0
        while (position < body.size) {
            val lineEnd = indexOf(body, CRLF, position)
            if (lineEnd < 0) break
            val size = String(body, position, lineEnd - position, Charsets.ISO_8859_1).substringBefore(';').trim().toIntOrNull(HEX_RADIX)
            if (size == null || size <= 0) break
            val start = lineEnd + CRLF.size
            val end = minOf(start + size, body.size)
            out.write(body, start, end - start)
            position = end + CRLF.size
        }
        return out.toByteArray()
    }

    private fun indexOf(bytes: ByteArray, pattern: ByteArray, from: Int = 0): Int {
        for (index in from..bytes.size - pattern.size) {
            if (pattern.indices.all { bytes[index + it] == pattern[it] }) return index
        }
        return -1
    }

    private const val HEX_RADIX = 16
    private val CRLF = "\r\n".toByteArray(Charsets.US_ASCII)
    private val CRLF_CRLF = "\r\n\r\n".toByteArray(Charsets.US_ASCII)
    private val LF_LF = "\n\n".toByteArray(Charsets.US_ASCII)
}
