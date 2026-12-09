package org.neteinstein.wifidoctor.core.data.router.http

import java.io.ByteArrayOutputStream

/** A response and whether its connection can carry the next request. */
internal class HttpRead(val response: RouterHttpResponse, val keepAlive: Boolean)

/**
 * Reads HTTP/1.x responses one after another from a kept-alive [socket]: the body ends after
 * `Content-Length` bytes, at the last chunk of a chunked body, or when the router closes the
 * connection. Anything malformed, or bigger than [maxBytes], fails the read (`null`).
 */
internal class HttpResponseReader(private val socket: RouterSocket, private val maxBytes: Int) {
    /** Received bytes not consumed yet: `buffer[start until end]`, which may run past the current response. */
    private var buffer = ByteArray(INITIAL_BUFFER_BYTES)
    private var start = 0
    private var end = 0
    private var closed = false

    private val available: Int get() = end - start

    suspend fun read(expectBody: Boolean = true): HttpRead? {
        while (true) {
            val (headLength, separator) = fill { headerEnd() } ?: return null
            val head = String(buffer, start, headLength, Charsets.ISO_8859_1).split('\n').map { it.trimEnd('\r') }
            consume(headLength + separator)
            val status = head.first().split(' ').filter { it.isNotEmpty() }
            if (status.size < 2 || !status[0].startsWith("HTTP/", ignoreCase = true)) return null
            val statusCode = status[1].toIntOrNull() ?: return null
            val headers = head.drop(1).mapNotNull { line ->
                val colon = line.indexOf(':')
                if (colon <= 0) null else line.substring(0, colon).trim() to line.substring(colon + 1).trim()
            }
            // An interim "100 Continue" precedes the real response.
            if (statusCode in INFORMATIONAL) continue
            val response = RouterHttpResponse(statusCode, headers, ByteArray(0))
            val connection = response.header("Connection")
            var keepAlive = if (status[0].equals(HTTP_1_0, ignoreCase = true)) {
                connection.equals("keep-alive", ignoreCase = true)
            } else {
                !connection.equals("close", ignoreCase = true)
            }
            val body = when {
                !expectBody || statusCode == NO_CONTENT || statusCode == NOT_MODIFIED -> ByteArray(0)

                response.header("Transfer-Encoding")?.contains("chunked", ignoreCase = true) == true -> readChunked() ?: return null

                response.header("Content-Length") != null -> {
                    val length = response.header("Content-Length")?.toIntOrNull()?.takeIf { it in 0..maxBytes } ?: return null
                    take(length) ?: return null
                }

                else -> {
                    keepAlive = false
                    readToEnd() ?: return null
                }
            }
            return HttpRead(RouterHttpResponse(statusCode, headers, body), keepAlive && !closed)
        }
    }

    private suspend fun readChunked(): ByteArray? {
        val body = ByteArrayOutputStream()
        while (true) {
            val lineLength = fill { lineEnd() } ?: return null
            val size = String(buffer, start, lineLength, Charsets.ISO_8859_1).substringBefore(';').trim().toIntOrNull(HEX) ?: return null
            consume(lineLength + CRLF.size)
            if (size < 0 || body.size() + size > maxBytes) return null
            if (size == 0) {
                // Trailers, if any, end with an empty line.
                while (true) {
                    val trailerLength = fill { lineEnd() } ?: return null
                    consume(trailerLength + CRLF.size)
                    if (trailerLength == 0) return body.toByteArray()
                }
            }
            body.write(take(size) ?: return null)
            fill { if (available >= CRLF.size) Unit else null } ?: return null
            consume(CRLF.size)
        }
    }

    private suspend fun take(length: Int): ByteArray? {
        fill { if (available >= length) Unit else null } ?: return null
        return buffer.copyOfRange(start, start + length).also { consume(length) }
    }

    private suspend fun readToEnd(): ByteArray? {
        while (!closed) {
            if (!receive() || available > maxBytes) return null
        }
        return buffer.copyOfRange(start, end).also { consume(available) }
    }

    /** Reads until [found] returns something (it returns `null` to ask for more bytes). */
    private suspend fun <T : Any> fill(found: () -> T?): T? {
        while (true) {
            found()?.let { return it }
            if (closed || available > maxBytes || !receive()) return null
        }
    }

    /** Appends what the socket has; `false` on an error or timeout. */
    private suspend fun receive(): Boolean {
        if (buffer.size - end < READ_CHUNK_BYTES) makeRoom()
        val chunk = ByteArray(READ_CHUNK_BYTES)
        val count = socket.read(chunk) ?: return false
        if (count < 0) {
            closed = true
        } else {
            chunk.copyInto(buffer, end, 0, count)
            end += count
        }
        return true
    }

    private fun makeRoom() {
        val needed = available + READ_CHUNK_BYTES
        val next = if (needed > buffer.size) ByteArray(maxOf(buffer.size * 2, needed)) else buffer
        buffer.copyInto(next, 0, start, end)
        end = available
        start = 0
        buffer = next
    }

    private fun consume(count: Int) {
        start += count
        if (start == end) {
            start = 0
            end = 0
        }
    }

    /** Length of the head and of its separator (CRLF CRLF, or LF LF from sloppy servers). */
    private fun headerEnd(): Pair<Int, Int>? {
        indexOf(CRLF_CRLF)?.let { return it to CRLF_CRLF.size }
        return indexOf(LF_LF)?.let { it to LF_LF.size }
    }

    private fun lineEnd(): Int? = indexOf(CRLF)

    /** Offset of [pattern] from [start], or `null`. */
    private fun indexOf(pattern: ByteArray): Int? {
        for (index in start..end - pattern.size) {
            if (pattern.indices.all { buffer[index + it] == pattern[it] }) return index - start
        }
        return null
    }

    private companion object {
        const val INITIAL_BUFFER_BYTES = 32 * 1_024
        const val READ_CHUNK_BYTES = 16 * 1_024
        const val HEX = 16
        const val NO_CONTENT = 204
        const val NOT_MODIFIED = 304
        const val HTTP_1_0 = "HTTP/1.0"
        val INFORMATIONAL = 100..199
        val CRLF = "\r\n".toByteArray(Charsets.US_ASCII)
        val CRLF_CRLF = "\r\n\r\n".toByteArray(Charsets.US_ASCII)
        val LF_LF = "\n\n".toByteArray(Charsets.US_ASCII)
    }
}
