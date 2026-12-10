package org.neteinstein.wifidoctor.core.data.router.http

/**
 * A scripted connection. Each [write] takes the next scripted reply (or asks [responder]) and makes
 * its bytes readable, one [read] per part. Once a reply's parts are read, [read] returns `-1` if the
 * reply closes the connection, or `null` (a timeout) if it does not.
 */
internal class FakeRouterSocket(
    override val certificateSha256: String? = null,
    /** Answers a request (as ISO-8859-1 text) when no scripted reply is left; `null` sends nothing. */
    var responder: ((String) -> String?)? = null,
) : RouterSocket {
    private class Reply(val parts: List<ByteArray>, val close: Boolean, val writeFails: Boolean)

    private val script = ArrayDeque<Reply>()
    private val pending = ArrayDeque<ByteArray>()
    private var offset = 0
    private var endOfStream = false

    /** Everything sent, one entry per [write]. */
    val written = mutableListOf<ByteArray>()

    /** [written] as text. */
    val requests: List<String> get() = written.map { String(it, Charsets.ISO_8859_1) }

    var isClosed = false
        private set

    /** Queues a reply to the next request; each part arrives in its own [read]. */
    fun reply(vararg parts: String, close: Boolean = false): FakeRouterSocket = replyBytes(
        *parts.map { it.toByteArray(Charsets.ISO_8859_1) }.toTypedArray(),
        close = close,
    )

    fun replyBytes(vararg parts: ByteArray, close: Boolean = false): FakeRouterSocket = apply {
        script.addLast(Reply(parts.toList(), close, writeFails = false))
    }

    /** The next request's write fails, as on a broken connection. */
    fun failNextWrite(): FakeRouterSocket = apply { script.addLast(Reply(emptyList(), close = true, writeFails = true)) }

    /** Lets bytes arrive without a request, e.g. a Telnet banner. */
    fun push(text: String, close: Boolean = false): FakeRouterSocket = apply {
        if (text.isNotEmpty()) pending.addLast(text.toByteArray(Charsets.ISO_8859_1))
        if (close) endOfStream = true
    }

    override suspend fun write(bytes: ByteArray): Boolean {
        if (isClosed) return false
        written += bytes
        val next = script.removeFirstOrNull()
        if (next != null) {
            if (next.writeFails) return false
            pending.addAll(next.parts.filter { it.isNotEmpty() })
            if (next.close) endOfStream = true
            return true
        }
        responder?.invoke(String(bytes, Charsets.ISO_8859_1))?.let { pending.addLast(it.toByteArray(Charsets.ISO_8859_1)) }
        return true
    }

    override suspend fun read(buffer: ByteArray): Int? {
        if (isClosed) return null
        val part = pending.firstOrNull() ?: return if (endOfStream) -1 else null
        val count = minOf(buffer.size, part.size - offset)
        part.copyInto(buffer, 0, offset, offset + count)
        offset += count
        if (offset >= part.size) {
            pending.removeFirst()
            offset = 0
        }
        return count
    }

    override fun close() {
        isClosed = true
    }
}

/** One call to [FakeRouterSocketFactory.connect]. */
internal data class RouterConnect(val address: String, val port: Int, val tls: RouterTls?)

/**
 * Hands out queued connection results in order ([open], [unreachable], [mismatch]); once they run out,
 * [fallback] decides. Records every connect.
 */
internal class FakeRouterSocketFactory(var connectionId: Long? = 1L) : RouterSocketFactory {
    private val results = ArrayDeque<RouterConnection>()

    val connects = mutableListOf<RouterConnect>()

    /** Sockets handed out, in order. */
    val sockets = mutableListOf<FakeRouterSocket>()

    var fallback: () -> RouterConnection = { RouterConnection.Unreachable }

    fun open(vararg sockets: FakeRouterSocket): FakeRouterSocketFactory = apply {
        sockets.forEach { results.addLast(RouterConnection.Open(it)) }
    }

    fun unreachable(): FakeRouterSocketFactory = apply { results.addLast(RouterConnection.Unreachable) }

    fun mismatch(): FakeRouterSocketFactory = apply { results.addLast(RouterConnection.CertificateMismatch) }

    override suspend fun connect(address: String, port: Int, tls: RouterTls?): RouterConnection {
        connects += RouterConnect(address, port, tls)
        val result = results.removeFirstOrNull() ?: fallback()
        if (result is RouterConnection.Open) (result.socket as? FakeRouterSocket)?.let { sockets += it }
        return result
    }

    override suspend fun wifiConnectionId(): Long? = connectionId
}

/** An HTTP/1.1 response with a `Content-Length`. */
internal fun httpResponse(
    status: Int = 200,
    body: String = "",
    headers: List<Pair<String, String>> = emptyList(),
    reason: String = "OK",
): String {
    val bytes = body.toByteArray(Charsets.UTF_8)
    val head = buildString {
        append("HTTP/1.1 $status $reason\r\n")
        headers.forEach { (name, value) -> append("$name: $value\r\n") }
        append("Content-Length: ${bytes.size}\r\n\r\n")
    }
    return head + String(bytes, Charsets.ISO_8859_1)
}

/** The body of a request [FakeRouterSocket] recorded, after the blank line. */
internal fun requestBody(request: String): String = String(
    request.substringAfter("\r\n\r\n").toByteArray(Charsets.ISO_8859_1),
    Charsets.UTF_8,
)

/** The first line of a recorded request, e.g. `POST /cgi/json-req HTTP/1.1`. */
internal fun requestLine(request: String): String = request.substringBefore("\r\n")

/** A header of a recorded request, or `null`. */
internal fun requestHeader(request: String, name: String): String? = request.substringBefore("\r\n\r\n")
    .split("\r\n")
    .drop(1)
    .firstOrNull { it.substringBefore(':').equals(name, ignoreCase = true) }
    ?.substringAfter(':')
    ?.trim()
