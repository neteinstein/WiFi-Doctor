package org.neteinstein.wifidoctor.core.data.router.http

import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import org.junit.Test

class HttpResponseReaderTest {
    /** A socket that already holds [parts], one per read, then ends (or times out when [close] is false). */
    private fun reader(vararg parts: String, close: Boolean = true, maxBytes: Int = 1_024 * 1_024): HttpResponseReader {
        val socket = FakeRouterSocket()
        parts.forEach { socket.push(it) }
        if (close) socket.push("", close = true)
        return HttpResponseReader(socket, maxBytes)
    }

    @Test
    fun `reads a body by its Content-Length and keeps the connection`() = runTest {
        val response = "HTTP/1.1 200 OK\r\nContent-Type: text/plain\r\nContent-Length: 5\r\n\r\nhello"
        val read = assertNotNull(reader(response, close = false).read())

        assertEquals(200, read.response.statusCode)
        assertEquals("hello", read.response.bodyText)
        assertEquals("text/plain", read.response.header("content-type"))
        assertTrue(read.keepAlive)
    }

    @Test
    fun `reads a response split across many reads`() = runTest {
        val read = assertNotNull(reader("HTT", "P/1.1 200 OK\r\nContent-Le", "ngth: 11\r\n", "\r\nhello", " world", close = false).read())

        assertEquals("hello world", read.response.bodyText)
    }

    @Test
    fun `reads responses one after another from the same connection`() = runTest {
        val reader = reader(httpResponse(body = "one") + httpResponse(status = 404, body = "two", reason = "Not Found"), close = false)

        assertEquals("one", reader.read()?.response?.bodyText)
        val second = assertNotNull(reader.read())
        assertEquals(404, second.response.statusCode)
        assertEquals("two", second.response.bodyText)
        assertNull(reader.read(), "nothing more arrives: a timeout")
    }

    @Test
    fun `reads a chunked body with extensions and trailers`() = runTest {
        val read = assertNotNull(
            reader(
                "HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\n",
                "5;name=value\r\nhello\r\n",
                "6\r\n world\r\n",
                "0\r\nX-Trailer: yes\r\n\r\n",
                close = false,
            ).read(),
        )

        assertEquals("hello world", read.response.bodyText)
        assertTrue(read.keepAlive)
    }

    @Test
    fun `a body with neither length nor chunks ends with the connection`() = runTest {
        val read = assertNotNull(reader("HTTP/1.1 200 OK\r\nContent-Type: text/html\r\n\r\n<html>", "</html>").read())

        assertEquals("<html></html>", read.response.bodyText)
        assertFalse(read.keepAlive)
    }

    @Test
    fun `honours Connection close and HTTP 1_0 defaults`() = runTest {
        suspend fun keepAlive(head: String) = assertNotNull(reader("$head\r\nContent-Length: 0\r\n\r\n", close = false).read()).keepAlive

        assertFalse(keepAlive("HTTP/1.1 200 OK\r\nConnection: close"))
        assertFalse(keepAlive("HTTP/1.0 200 OK"))
        assertTrue(keepAlive("HTTP/1.0 200 OK\r\nConnection: Keep-Alive"))
    }

    @Test
    fun `a connection the router closed right after the body cannot be reused`() = runTest {
        val socket = FakeRouterSocket().push("HTTP/1.1 200 OK\r\nContent-Length: 2\r\n\r\nok").push("", close = true)
        val reader = HttpResponseReader(socket, 1_024)
        // The first read already sees the whole response; closing is only noticed later.
        assertTrue(assertNotNull(reader.read()).keepAlive)
        assertNull(reader.read())
    }

    @Test
    fun `skips an interim 100 Continue`() = runTest {
        val responses = "HTTP/1.1 100 Continue\r\n\r\nHTTP/1.1 201 Created\r\nContent-Length: 2\r\n\r\nok"
        val read = assertNotNull(reader(responses, close = false).read())

        assertEquals(201, read.response.statusCode)
        assertEquals("ok", read.response.bodyText)
    }

    @Test
    fun `no body for 204, 304 and when none is expected`() = runTest {
        assertEquals(0, assertNotNull(reader("HTTP/1.1 204 No Content\r\n\r\n", close = false).read()).response.body.size)
        assertEquals(0, assertNotNull(reader("HTTP/1.1 304 Not Modified\r\n\r\n", close = false).read()).response.body.size)
        val head = assertNotNull(reader("HTTP/1.1 200 OK\r\nContent-Length: 10\r\n\r\n", close = false).read(expectBody = false))
        assertEquals(0, head.response.body.size)
        assertEquals("10", head.response.header("Content-Length"))
    }

    @Test
    fun `accepts bare LF line endings and ignores header lines without a colon`() = runTest {
        val read = assertNotNull(reader("HTTP/1.1 200 OK\nX-A: 1\nnonsense\n: empty name\nContent-Length: 2\n\nok", close = false).read())

        assertEquals("ok", read.response.bodyText)
        assertEquals(listOf("X-A" to "1", "Content-Length" to "2"), read.response.headers)
    }

    @Test
    fun `keeps repeated headers`() = runTest {
        val read = assertNotNull(reader(httpResponse(headers = listOf("Set-Cookie" to "a=1", "set-cookie" to "b=2")), close = false).read())

        assertEquals(listOf("a=1", "b=2"), read.response.headers("Set-Cookie"))
        assertNull(read.response.header("X-Missing"))
    }

    @Test
    fun `refuses malformed status lines`() = runTest {
        assertNull(reader("HTTP/1.1\r\n\r\n").read())
        assertNull(reader("FTP/1.1 200 OK\r\n\r\n").read())
        assertNull(reader("HTTP/1.1 abc OK\r\n\r\n").read())
    }

    @Test
    fun `refuses bodies bigger than the limit`() = runTest {
        assertNull(reader("HTTP/1.1 200 OK\r\nContent-Length: 2000\r\n\r\n", close = false, maxBytes = 1_000).read())
        assertNull(reader("HTTP/1.1 200 OK\r\nContent-Length: -1\r\n\r\n", close = false).read())
        assertNull(reader("HTTP/1.1 200 OK\r\nContent-Length: many\r\n\r\n", close = false).read())
        assertNull(reader("HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\n800\r\n", close = false, maxBytes = 1_000).read())
        assertNull(reader("HTTP/1.1 200 OK\r\n\r\n" + "x".repeat(1_500), maxBytes = 1_000).read())
        assertNull(reader("HTTP/1.1 200 OK\r\nX-Long: " + "y".repeat(1_500), close = false, maxBytes = 1_000).read())
    }

    @Test
    fun `fails on a truncated or broken response`() = runTest {
        assertNull(reader("HTTP/1.1 200 OK\r\nContent-Length: 10\r\n\r\nshort").read())
        assertNull(reader("HTTP/1.1 200 OK\r\nContent-Length: 10\r\n\r\nshort", close = false).read())
        assertNull(reader("HTTP/1.1 200 OK\r\nContent").read())
        assertNull(reader("HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\nzz\r\n").read())
        assertNull(reader("HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\n2\r\nok").read())
        assertNull(reader("HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\n2\r\nok\r\n0\r\n").read())
        assertNull(reader("HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\n").read())
        assertNull(reader("HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\n4\r\nok").read())
        assertNull(reader("HTTP/1.1 200 OK\r\n\r\npartial", close = false).read())
    }

    @Test
    fun `grows its buffer for bodies bigger than one read`() = runTest {
        val body = ByteArray(100_000) { (it % 251).toByte() }
        val socket = FakeRouterSocket()
            .push("HTTP/1.1 200 OK\r\nContent-Length: ${body.size}\r\n\r\n")
            .push(String(body, Charsets.ISO_8859_1))
            .push(httpResponse(body = "next"))
        val reader = HttpResponseReader(socket, 1_024 * 1_024)

        assertContentEquals(body, assertNotNull(reader.read()).response.body)
        assertEquals("next", reader.read()?.response?.bodyText)
    }
}
