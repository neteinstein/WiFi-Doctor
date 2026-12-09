package org.neteinstein.wifidoctor.core.data.router.http

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.neteinstein.wifidoctor.core.model.RouterError
import org.neteinstein.wifidoctor.core.model.RouterScheme

class RouterHttpClientTest {
    private val sockets = FakeRouterSocketFactory()

    private fun client(scheme: RouterScheme = RouterScheme.HTTP, port: Int = scheme.defaultPort, pinned: String? = null) =
        RouterHttpClient(sockets, "192.168.1.1", scheme, port, pinned)

    @Test
    fun `sends a minimal GET to the router's own address`() = runTest {
        val socket = FakeRouterSocket().reply(httpResponse(body = "page"))
        sockets.open(socket)

        val response = assertNotNull(client().get("/index.html", listOf("X-Requested-With" to "XMLHttpRequest")))

        assertEquals("page", response.bodyText)
        assertEquals(listOf(RouterConnect("192.168.1.1", 80, null)), sockets.connects)
        assertEquals(
            "GET /index.html HTTP/1.1\r\nHost: 192.168.1.1\r\nUser-Agent: Mozilla/5.0 (Linux; Android) WiFiDoctor\r\n" +
                "Accept: */*\r\nConnection: keep-alive\r\nX-Requested-With: XMLHttpRequest\r\n\r\n",
            socket.requests.single(),
        )
    }

    @Test
    fun `names the port in the Host header only when it is not the scheme's default`() = runTest {
        suspend fun host(scheme: RouterScheme, port: Int, presented: String?): String? {
            val socket = FakeRouterSocket(certificateSha256 = presented).reply(httpResponse())
            sockets.open(socket)
            client(scheme, port).get("/")
            return requestHeader(socket.requests.single(), "Host")
        }

        assertEquals("192.168.1.1:8080", host(RouterScheme.HTTP, 8080, null))
        assertEquals("192.168.1.1", host(RouterScheme.HTTPS, 443, "ab"))
        assertEquals("192.168.1.1:8443", host(RouterScheme.HTTPS, 8443, "ab"))
        assertEquals(listOf(8080, 443, 8443), sockets.connects.map { it.port })
    }

    @Test
    fun `POSTs url-encoded forms`() = runTest {
        val socket = FakeRouterSocket().reply(httpResponse(body = "{}"))
        sockets.open(socket)

        client().postForm("/login.cgi", listOf("User Name" to "admin", "Pass" to "a b&c=d/é"))

        val request = socket.requests.single()
        assertEquals("POST /login.cgi HTTP/1.1", requestLine(request))
        assertEquals("application/x-www-form-urlencoded", requestHeader(request, "Content-Type"))
        assertEquals("User+Name=admin&Pass=a+b%26c%3Dd%2F%C3%A9", requestBody(request))
        assertEquals("41", requestHeader(request, "Content-Length"))
    }

    @Test
    fun `POSTs a raw body without a content type, and an empty one with a length`() = runTest {
        val socket = FakeRouterSocket().reply(httpResponse()).reply(httpResponse())
        sockets.open(socket)
        val client = client()

        client.post("/raw", "x=1".toByteArray(), contentType = null)
        client.post("/empty", ByteArray(0), contentType = "text/plain")

        assertNull(requestHeader(socket.requests[0], "Content-Type"))
        assertEquals("x=1", requestBody(socket.requests[0]))
        assertEquals("0", requestHeader(socket.requests[1], "Content-Length"))
    }

    @Test
    fun `keeps one connection for consecutive requests`() = runTest {
        val socket = FakeRouterSocket().reply(httpResponse(body = "1")).reply(httpResponse(body = "2"))
        sockets.open(socket)
        val client = client()

        assertEquals("1", client.get("/a")?.bodyText)
        assertEquals("2", client.get("/b")?.bodyText)
        assertEquals(1, sockets.connects.size)
        assertFalse(socket.isClosed)

        client.close()
        assertTrue(socket.isClosed)
    }

    @Test
    fun `opens a new connection after the router says close`() = runTest {
        val first = FakeRouterSocket().reply(httpResponse(headers = listOf("Connection" to "close"), body = "1"))
        val second = FakeRouterSocket().reply(httpResponse(body = "2"))
        sockets.open(first, second)
        val client = client()

        assertEquals("1", client.get("/a")?.bodyText)
        assertTrue(first.isClosed)
        assertEquals("2", client.get("/b")?.bodyText)
        assertEquals(2, sockets.connects.size)
    }

    @Test
    fun `resends once on a fresh connection when the kept one was closed by the router`() = runTest {
        val stale = FakeRouterSocket().reply(httpResponse(body = "1")).reply("", close = true)
        val fresh = FakeRouterSocket().reply(httpResponse(body = "2"))
        sockets.open(stale, fresh)
        val client = client()
        client.get("/a")

        assertEquals("2", client.get("/b")?.bodyText)
        assertTrue(stale.isClosed)
        assertEquals("GET /b HTTP/1.1", requestLine(fresh.requests.single()))
    }

    @Test
    fun `resends after a failed write too, but never twice`() = runTest {
        val stale = FakeRouterSocket().reply(httpResponse(body = "1")).failNextWrite()
        val fresh = FakeRouterSocket()
        sockets.open(stale, fresh)
        val client = client()
        client.get("/a")

        assertNull(client.get("/b"), "the fresh connection does not answer either")
        assertEquals(2, sockets.connects.size)
        assertTrue(fresh.isClosed)
        assertFalse(client.wasUnreachable)
        assertEquals(RouterError.UNREACHABLE, client.failure())
    }

    @Test
    fun `does not resend requests bound to their connection`() = runTest {
        val stale = FakeRouterSocket().reply(httpResponse(body = "1")).reply("", close = true)
        sockets.open(stale)
        val client = client()
        client.get("/a")

        assertNull(client.postForm("/login.cgi", listOf("a" to "b"), retry = false))
        assertEquals(1, sockets.connects.size)
    }

    @Test
    fun `does not resend on a connection it just opened`() = runTest {
        sockets.open(FakeRouterSocket().reply("garbage\r\n\r\n"))

        assertNull(client().get("/"))
        assertEquals(1, sockets.connects.size)
    }

    @Test
    fun `reports an unreachable router`() = runTest {
        sockets.unreachable()
        val client = client()

        assertNull(client.get("/"))
        assertTrue(client.wasUnreachable)
        assertEquals(RouterError.UNREACHABLE, client.failure())

        sockets.open(FakeRouterSocket().reply(httpResponse()))
        assertNotNull(client.get("/"))
        assertFalse(client.wasUnreachable)
    }

    @Test
    fun `gives up on a router that never answers`() = runTest {
        val silent = object : RouterSocket {
            var closed = false

            override suspend fun write(bytes: ByteArray) = true

            override suspend fun read(buffer: ByteArray): Int = awaitCancellation()

            override fun close() {
                closed = true
            }
        }
        sockets.fallback = { RouterConnection.Open(silent) }

        assertNull(RouterHttpClient(sockets, "192.168.1.1", timeoutMillis = 1_000).get("/"))
        assertTrue(silent.closed)
    }

    @Test
    fun `keeps the router's cookies and sends them back`() = runTest {
        val socket = FakeRouterSocket()
            .reply(httpResponse(headers = listOf("sid=abc; Path=/; HttpOnly", "lang=en", "broken").map { "Set-Cookie" to it }))
            .reply(httpResponse(headers = listOf("Set-Cookie" to "lang=; Max-Age=0")))
            .reply(httpResponse())
            .reply(httpResponse())
        sockets.open(socket)
        val client = client()

        client.get("/login")
        assertEquals("abc", client.cookie("sid"))
        assertEquals("en", client.cookie("lang"))
        client.get("/page")
        assertEquals("sid=abc; lang=en", requestHeader(socket.requests[1], "Cookie"))
        assertNull(client.cookie("lang"), "a cookie set to nothing is dropped")

        client.setCookie("Cookie", "body:Language:english:id=-1")
        client.get("/next")
        assertEquals("sid=abc; Cookie=body:Language:english:id=-1", requestHeader(socket.requests[2], "Cookie"))

        client.clearCookies()
        client.get("/last")
        assertNull(requestHeader(socket.requests[3], "Cookie"))
    }

    @Test
    fun `form-encodes like a browser`() {
        assertEquals("a+b%26c%3Dd%2F%C3%A9%2B", RouterHttpClient.formEncode("a b&c=d/é+"))
        assertEquals("abc-_.*", RouterHttpClient.formEncode("abc-_.*"))
    }

    @Test
    fun `plain HTTP never pins a certificate`() = runTest {
        sockets.open(FakeRouterSocket().reply(httpResponse()))
        val client = client(pinned = "ABCD")

        assertNull(client.certificateSha256)
        client.get("/")
        assertNull(sockets.connects.single().tls)
        assertNull(client.certificateSha256)
    }

    @Test
    fun `HTTPS trusts the first certificate and pins it for later connections`() = runTest {
        val first = FakeRouterSocket(certificateSha256 = "ABCDEF").reply(httpResponse(headers = listOf("Connection" to "close")))
        val second = FakeRouterSocket(certificateSha256 = "abcdef").reply(httpResponse())
        sockets.open(first, second)
        val client = client(RouterScheme.HTTPS)

        assertNotNull(client.get("/"))
        assertEquals("abcdef", client.certificateSha256)
        assertNotNull(client.get("/"))
        assertEquals(listOf(RouterTls(null), RouterTls("abcdef")), sockets.connects.map { it.tls })
        assertFalse(client.certificateMismatch)
    }

    @Test
    fun `HTTPS accepts the pinned certificate whatever its case`() = runTest {
        sockets.open(FakeRouterSocket(certificateSha256 = "ABCDEF").reply(httpResponse()))
        val client = client(RouterScheme.HTTPS, pinned = "abcdef")

        assertNotNull(client.get("/"))
        assertEquals(RouterTls("abcdef"), sockets.connects.single().tls)
        assertEquals("abcdef", client.certificateSha256)
    }

    @Test
    fun `a changed certificate stops every request, without retrying`() = runTest {
        sockets.mismatch()
        val client = client(RouterScheme.HTTPS, pinned = "abcdef")

        assertNull(client.get("/"))
        assertTrue(client.certificateMismatch)
        assertFalse(client.wasUnreachable)
        assertEquals(RouterError.CERTIFICATE_CHANGED, client.failure())

        sockets.open(FakeRouterSocket(certificateSha256 = "abcdef").reply(httpResponse()))
        assertNull(client.get("/"), "nothing more is sent to a router that changed its certificate")
        assertEquals(1, sockets.connects.size)
    }

    @Test
    fun `checks the pin itself, whatever the socket factory did`() = runTest {
        val impostor = FakeRouterSocket(certificateSha256 = "999999").reply(httpResponse())
        sockets.open(impostor)
        val client = client(RouterScheme.HTTPS, pinned = "abcdef")

        assertNull(client.get("/"))
        assertTrue(impostor.isClosed)
        assertTrue(impostor.written.isEmpty(), "no request reaches it")
        assertEquals(RouterError.CERTIFICATE_CHANGED, client.failure())
    }

    @Test
    fun `refuses a TLS connection without a certificate`() = runTest {
        val socket = FakeRouterSocket(certificateSha256 = null).reply(httpResponse())
        sockets.open(socket)
        val client = client(RouterScheme.HTTPS)

        assertNull(client.get("/"))
        assertTrue(client.certificateMismatch)
        assertNull(client.certificateSha256)
        assertTrue(socket.written.isEmpty())
    }

    @Test
    fun `the retry of a stale connection stops at a changed certificate`() = runTest {
        val stale = FakeRouterSocket(certificateSha256 = "abcdef").reply(httpResponse()).reply("", close = true)
        sockets.open(stale).mismatch()
        val client = client(RouterScheme.HTTPS)
        client.get("/")

        assertNull(client.get("/"))
        assertEquals(RouterError.CERTIFICATE_CHANGED, client.failure())
        assertEquals(2, sockets.connects.size)
    }

    @Test
    fun `exposes the response's headers`() {
        val response = RouterHttpResponse(200, listOf("A" to "1", "a" to "2", "B" to "3"), "é".toByteArray())

        assertEquals("1", response.header("a"))
        assertEquals(listOf("1", "2"), response.headers("A"))
        assertEquals("é", response.bodyText)
    }
}
