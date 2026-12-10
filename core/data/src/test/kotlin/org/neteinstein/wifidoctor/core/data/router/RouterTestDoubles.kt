package org.neteinstein.wifidoctor.core.data.router

import java.io.ByteArrayOutputStream
import java.net.URLDecoder
import kotlinx.coroutines.awaitCancellation
import org.neteinstein.wifidoctor.core.data.router.http.RouterConnection
import org.neteinstein.wifidoctor.core.data.router.http.RouterSocket
import org.neteinstein.wifidoctor.core.data.router.http.RouterSocketFactory
import org.neteinstein.wifidoctor.core.data.router.http.RouterTls

/** An HTTP request a [ScriptedHttpRouter] received, on its [connection] (1 for the first one opened). */
internal class ReceivedRequest(
    val connection: Int,
    val method: String,
    val target: String,
    val headers: List<Pair<String, String>>,
    val body: String,
) {
    fun header(name: String): String? = headers.firstOrNull { it.first.equals(name, ignoreCase = true) }?.second

    /** The form fields of an `application/x-www-form-urlencoded` body. */
    fun form(): Map<String, String> = body.split('&').filter { it.isNotEmpty() }.associate { field ->
        URLDecoder.decode(field.substringBefore('='), "UTF-8") to URLDecoder.decode(field.substringAfter('=', ""), "UTF-8")
    }

    override fun toString(): String = "$method $target (#$connection)"
}

/** An HTTP/1.1 response, kept alive unless it says otherwise. */
internal fun httpResponse(status: Int = 200, body: String = "", headers: List<Pair<String, String>> = emptyList()): ByteArray {
    val bytes = body.toByteArray(Charsets.UTF_8)
    val head = buildString {
        append("HTTP/1.1 $status X\r\n")
        headers.forEach { (name, value) -> append("$name: $value\r\n") }
        append("Content-Length: ${bytes.size}\r\n\r\n")
    }
    return head.toByteArray(Charsets.ISO_8859_1) + bytes
}

/**
 * A router reached through fake sockets: every request goes to [handler], whose answer is sent back
 * (`null`: no answer, as if the connection died). Ports in [unreachablePorts] refuse connections;
 * TLS connections present [certificateSha256], or fail with a mismatch when [certificateMismatch].
 */
internal class ScriptedHttpRouter(var certificateSha256: String? = "ab".repeat(32), private val handler: (ReceivedRequest) -> ByteArray?) :
    RouterSocketFactory {
    val requests = mutableListOf<ReceivedRequest>()
    val connections = mutableListOf<Triple<String, Int, RouterTls?>>()
    val unreachablePorts = mutableSetOf<Int>()
    var certificateMismatch = false
    var wifiConnectionId: Long? = 1L
    var closedSockets = 0
        private set

    override suspend fun connect(address: String, port: Int, tls: RouterTls?): RouterConnection {
        connections += Triple(address, port, tls)
        if (port in unreachablePorts) return RouterConnection.Unreachable
        if (tls != null && certificateMismatch) return RouterConnection.CertificateMismatch
        return RouterConnection.Open(Socket(connections.size, certificateSha256.takeIf { tls != null }))
    }

    override suspend fun wifiConnectionId(): Long? = wifiConnectionId

    fun paths(): List<String> = requests.map { "${it.method} ${it.target}" }

    private inner class Socket(private val id: Int, override val certificateSha256: String?) : RouterSocket {
        private var pending = ByteArray(0)
        private var dead = false

        override suspend fun write(bytes: ByteArray): Boolean {
            if (dead) return false
            val split = indexOf(bytes, "\r\n\r\n".toByteArray())
            val head = String(bytes, 0, split, Charsets.ISO_8859_1).split("\r\n")
            val (method, target) = head.first().split(' ').let { it[0] to it[1] }
            val headers = head.drop(1).map { it.substringBefore(':').trim() to it.substringAfter(':').trim() }
            val body = String(bytes, split + 4, bytes.size - split - 4, Charsets.UTF_8)
            val request = ReceivedRequest(id, method, target, headers, body)
            requests += request
            val response = handler(request)
            if (response == null) dead = true else pending += response
            return true
        }

        override suspend fun read(buffer: ByteArray): Int? {
            if (pending.isEmpty()) return if (dead) null else -1
            val count = minOf(buffer.size, pending.size)
            pending.copyInto(buffer, 0, 0, count)
            pending = pending.copyOfRange(count, pending.size)
            return count
        }

        override fun close() {
            closedSockets++
        }
    }

    private fun indexOf(bytes: ByteArray, pattern: ByteArray): Int =
        (0..bytes.size - pattern.size).first { start -> pattern.indices.all { bytes[start + it] == pattern[it] } }
}

/**
 * A Telnet peer: sends [greeting] on connect, then [onLine] answers each line written to it (`null`:
 * hang up). With [silent], it never sends anything once out of things to say (reads wait forever).
 */
internal class ScriptedTelnetSocket(
    greeting: ByteArray = ByteArray(0),
    private val silent: Boolean = false,
    private val chunkSize: Int = Int.MAX_VALUE,
    private val onLine: (String) -> String? = { "" },
) : RouterSocket {
    private val pending = ArrayDeque<Byte>().apply { greeting.forEach(::add) }
    private var hungUp = false
    private val partial = StringBuilder()
    val lines = mutableListOf<String>()
    val written = ByteArrayOutputStream()
    var failWrites = false
    var closed = false
        private set

    override suspend fun write(bytes: ByteArray): Boolean {
        if (failWrites) return false
        written.write(bytes)
        // Option refusals are not part of any line.
        if (bytes.firstOrNull() == IAC) return true
        partial.append(String(bytes, Charsets.UTF_8))
        while ("\r\n" in partial) {
            val line = partial.substring(0, partial.indexOf("\r\n"))
            partial.delete(0, line.length + 2)
            lines += line
            val answer = onLine(line)
            if (answer == null) hungUp = true else answer.toByteArray(Charsets.UTF_8).forEach(pending::add)
        }
        return true
    }

    fun send(bytes: ByteArray) = bytes.forEach(pending::add)

    override suspend fun read(buffer: ByteArray): Int? {
        if (pending.isEmpty()) {
            if (silent && !hungUp) awaitCancellation()
            return -1
        }
        val count = minOf(buffer.size, pending.size, chunkSize)
        repeat(count) { buffer[it] = pending.removeFirst() }
        return count
    }

    override fun close() {
        closed = true
    }
}

private const val IAC: Byte = -1
