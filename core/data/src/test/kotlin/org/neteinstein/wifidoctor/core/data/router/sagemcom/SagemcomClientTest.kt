package org.neteinstein.wifidoctor.core.data.router.sagemcom

import java.net.URLDecoder
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.junit.Test
import org.neteinstein.wifidoctor.core.data.router.RouterRead
import org.neteinstein.wifidoctor.core.data.router.http.FakeRouterSocket
import org.neteinstein.wifidoctor.core.data.router.http.FakeRouterSocketFactory
import org.neteinstein.wifidoctor.core.data.router.http.RouterHttpClient
import org.neteinstein.wifidoctor.core.data.router.http.httpResponse
import org.neteinstein.wifidoctor.core.data.router.http.requestBody
import org.neteinstein.wifidoctor.core.data.router.http.requestHeader
import org.neteinstein.wifidoctor.core.data.router.http.requestLine
import org.neteinstein.wifidoctor.core.model.RouterClientLink
import org.neteinstein.wifidoctor.core.model.RouterCredentials
import org.neteinstein.wifidoctor.core.model.RouterError
import org.neteinstein.wifidoctor.core.model.RouterPasswordHash
import org.neteinstein.wifidoctor.core.model.RouterResult
import org.neteinstein.wifidoctor.core.model.RouterScheme

/** Auth keys below were computed with Python's `hashlib`, as the reference client does, for cnonce 4242. */
class SagemcomClientTest {
    private val sockets = FakeRouterSocketFactory()
    private val credentials = RouterCredentials("admin", "secret")

    /** Always draws the same client nonce, so auth keys are known in advance. */
    private val random = object : Random() {
        override fun nextBits(bitCount: Int): Int = 0

        override fun nextInt(until: Int): Int = CNONCE.also { check(until == SagemcomProtocol.NONCE_BOUND) }
    }

    private lateinit var http: RouterHttpClient

    private fun client(
        hash: RouterPasswordHash? = RouterPasswordHash.MD5,
        scheme: RouterScheme = RouterScheme.HTTP,
        pinned: String? = null,
    ): SagemcomClient {
        http = RouterHttpClient(sockets, "192.168.1.1", scheme, pinnedSha256 = pinned)
        return SagemcomClient(http, hash, random)
    }

    private fun socket(vararg bodies: String) = FakeRouterSocket().apply { bodies.forEach { reply(httpResponse(body = it)) } }

    /** The JSON-req request a recorded HTTP request carried. */
    private fun jsonRequest(raw: String): JsonObject {
        val form = requestBody(raw)
        assertTrue(form.startsWith("req="), form)
        return Json.parseToJsonElement(URLDecoder.decode(form.removePrefix("req="), "UTF-8")).jsonObject["request"]!!.jsonObject
    }

    private fun JsonObject.method(): String? = this["actions"].asArray().firstOrNull()?.string("method")

    @Test
    fun `logs in, reads and logs out over JSON-req without ever sending the password`() = runTest {
        val loggedOut = SagemcomFixtures.replyError(SagemcomProtocol.REQUEST_NO_ERROR)
        val socket = socket(SagemcomFixtures.LOGIN_OK, SagemcomFixtures.READ_FIBRE, loggedOut)
        sockets.open(socket)
        val client = client()

        assertEquals(RouterResult.Success(Unit), client.login(credentials))
        val read = assertIs<RouterRead.Data>(client.read())
        client.logout()

        assertEquals("FAST5670_NOS", read.snapshot.info.model)
        assertEquals(3, read.snapshot.radios.size)
        assertEquals(5, read.snapshot.clients.size)
        assertFalse(client.isCleartextLogin)
        assertNull(client.certificateSha256)

        val (login, getValues, logout) = socket.requests.map(::jsonRequest)
        assertEquals("POST /cgi/json-req HTTP/1.1", requestLine(socket.requests[0]))
        assertEquals("application/x-www-form-urlencoded", requestHeader(socket.requests[0], "Content-Type"))
        socket.requests.forEach { assertFalse("secret" in it, "the password never travels") }

        assertEquals("logIn", login.method())
        assertEquals(JsonPrimitive(0), login["id"])
        assertEquals(JsonPrimitive(0), login["session-id"])
        assertEquals(JsonPrimitive(true), login["priority"])
        assertEquals(JsonPrimitive(CNONCE), login["cnonce"])
        assertEquals(JsonPrimitive("c292147e7f408748d37dee8230ca3c19"), login["auth-key"])

        assertEquals("getValue", getValues.method())
        assertEquals(SagemcomMapper.XPATHS.size, getValues["actions"].asArray().size)
        assertEquals(JsonPrimitive(1), getValues["id"])
        assertEquals(JsonPrimitive(SagemcomFixtures.SESSION_ID), getValues["session-id"])
        assertEquals(JsonPrimitive(false), getValues["priority"])
        assertEquals(JsonPrimitive("8e8fe0a2dfd32cec7727e471dee3b949"), getValues["auth-key"])

        assertEquals("logOut", logout.method())
        assertEquals(JsonPrimitive(2), logout["id"])
        assertEquals(JsonPrimitive("bd4baa66fea30298e8ca852ae7c0afd7"), logout["auth-key"])

        assertEquals(RouterRead.SessionExpired, client.read(), "logged out")
        assertEquals(3, socket.requests.size)
    }

    @Test
    fun `falls back to SHA-512 when MD5 is refused`() = runTest {
        val socket = socket(SagemcomFixtures.LOGIN_WRONG, SagemcomFixtures.LOGIN_OK, SagemcomFixtures.READ_FIBRE)
        sockets.open(socket)
        val client = client(hash = null)

        assertEquals(RouterResult.Success(Unit), client.login(credentials))
        assertIs<RouterRead.Data>(client.read())

        val (md5, sha512, read) = socket.requests.map(::jsonRequest)
        assertEquals(JsonPrimitive("c292147e7f408748d37dee8230ca3c19"), md5["auth-key"])
        assertEquals(JsonPrimitive(0), sha512["id"], "a new login starts counting again")
        assertEquals(
            JsonPrimitive(SHA512_LOGIN_KEY),
            sha512["auth-key"],
        )
        assertEquals(
            JsonPrimitive(SHA512_READ_KEY),
            read["auth-key"],
        )
    }

    @Test
    fun `a password refused with every hash method is wrong`() = runTest {
        val socket = socket(SagemcomFixtures.LOGIN_WRONG, SagemcomFixtures.loginActionError(SagemcomProtocol.AUTHENTICATION_ERROR))
        sockets.open(socket)

        assertEquals(RouterResult.Failure(RouterError.WRONG_CREDENTIALS), client(hash = null).login(credentials))
        assertEquals(2, socket.requests.size)
    }

    @Test
    fun `a known hash method is the only one tried`() = runTest {
        val socket = socket(SagemcomFixtures.LOGIN_WRONG)
        sockets.open(socket)

        assertEquals(RouterResult.Failure(RouterError.WRONG_CREDENTIALS), client(RouterPasswordHash.SHA512).login(credentials))
        assertEquals(1, socket.requests.size)
    }

    @Test
    fun `silence for one hash method is not taken for a wrong password`() = runTest {
        sockets.open(FakeRouterSocket(), socket(SagemcomFixtures.LOGIN_OK))
        assertEquals(RouterResult.Success(Unit), client(hash = null).login(credentials))

        sockets.open(socket(SagemcomFixtures.LOGIN_WRONG))
        assertEquals(RouterResult.Failure(RouterError.WRONG_CREDENTIALS), client(hash = null).login(credentials))

        sockets.open(FakeRouterSocket(), socket(SagemcomFixtures.LOGIN_WRONG))
        assertEquals(RouterResult.Failure(RouterError.WRONG_CREDENTIALS), client(hash = null).login(credentials))

        sockets.open(FakeRouterSocket(), FakeRouterSocket())
        assertEquals(RouterResult.Failure(RouterError.UNREACHABLE), client(hash = null).login(credentials))
    }

    @Test
    fun `an unreachable router or a changed certificate stops the login`() = runTest {
        sockets.unreachable()
        assertEquals(RouterResult.Failure(RouterError.UNREACHABLE), client(hash = null).login(credentials))
        assertEquals(1, sockets.connects.size)

        sockets.mismatch()
        assertEquals(
            RouterResult.Failure(RouterError.CERTIFICATE_CHANGED),
            client(hash = null, scheme = RouterScheme.HTTPS, pinned = "abcdef").login(credentials),
        )
        assertEquals(2, sockets.connects.size)
    }

    @Test
    fun `over HTTPS it reports the certificate it pinned`() = runTest {
        sockets.open(FakeRouterSocket(certificateSha256 = "ABCDEF").reply(httpResponse(body = SagemcomFixtures.LOGIN_OK)))
        val client = client(scheme = RouterScheme.HTTPS)

        assertEquals(RouterResult.Success(Unit), client.login(credentials))
        assertEquals("abcdef", client.certificateSha256)
        assertEquals(443, sockets.connects.single().port)
    }

    @Test
    fun `maps login refusals`() = runTest {
        suspend fun login(body: String, hash: RouterPasswordHash? = null): RouterResult<Unit> {
            sockets.open(socket(body))
            return client(hash).login(credentials)
        }

        assertEquals(RouterResult.Failure(RouterError.LOCKED_OUT), login(SagemcomFixtures.replyError(SagemcomProtocol.LOGIN_RETRY)))
        assertEquals(
            RouterResult.Failure(RouterError.TOO_MANY_SESSIONS),
            login(SagemcomFixtures.replyError(SagemcomProtocol.MAX_SESSION_COUNT)),
        )
        assertEquals(RouterResult.Failure(RouterError.LOCKED_OUT), login(SagemcomFixtures.loginActionError(SagemcomProtocol.LOGIN_RETRY)))
        assertEquals(RouterResult.Failure(RouterError.UNSUPPORTED_FIRMWARE), login(SagemcomFixtures.INVALID_SESSION))
        assertEquals(RouterResult.Failure(RouterError.UNSUPPORTED_FIRMWARE), login("not json"))
        assertEquals(RouterResult.Failure(RouterError.UNSUPPORTED_FIRMWARE), login(SagemcomFixtures.loginActionError("XMO_OTHER_ERR")))
        assertEquals(
            RouterResult.Failure(RouterError.UNSUPPORTED_FIRMWARE),
            login(SagemcomFixtures.LOGIN_OK.replace("\"nonce\":\"2618475920\"", "\"other\":1")),
            "no server nonce",
        )
        assertEquals(
            RouterResult.Failure(RouterError.UNSUPPORTED_FIRMWARE),
            login(SagemcomFixtures.replyError(SagemcomProtocol.REQUEST_NO_ERROR)),
            "no login action in the reply",
        )
        assertEquals(8, sockets.connects.size, "no second hash method after a refusal that is not a wrong password")
    }

    @Test
    fun `an error page that is not a missing endpoint is unsupported firmware`() = runTest {
        val error = httpResponse(status = 500, body = """{"error":"internal"}""", reason = "Internal Server Error")
        sockets.open(FakeRouterSocket().reply(error))

        assertEquals(RouterResult.Failure(RouterError.UNSUPPORTED_FIRMWARE), client().login(credentials))
    }

    @Test
    fun `newer firmware without JSON-req logs in over REST`() = runTest {
        val socket = FakeRouterSocket()
            .reply(httpResponse(status = 404, body = "Not Found", reason = "Not Found"))
            .reply(httpResponse(headers = listOf("Set-Cookie" to "session=s1; Path=/")))
            .reply(httpResponse(body = SagemcomFixtures.REST_DEVICE))
            .reply(httpResponse(body = SagemcomFixtures.REST_HOME))
            .reply(httpResponse(status = 204, reason = "No Content"))
        sockets.open(socket)
        val client = client(hash = null)

        assertEquals(RouterResult.Success(Unit), client.login(credentials))
        assertTrue(client.isCleartextLogin, "the REST login posts the password, here over plain HTTP")
        val read = assertIs<RouterRead.Data>(client.read())
        client.logout()

        assertEquals("F@ST5670", read.snapshot.info.model)
        assertEquals(listOf(RouterClientLink.WIFI, RouterClientLink.ETHERNET), read.snapshot.clients.map { it.link })
        assertNull(read.snapshot.line)
        assertEquals(
            listOf("POST /cgi/json-req", "POST /api/v1/login", "GET /api/v1/device", "GET /api/v1/home", "POST /api/v1/logout"),
            socket.requests.map { requestLine(it).substringBeforeLast(" ") },
        )
        assertEquals("login=admin&password=secret", requestBody(socket.requests[1]))
        assertEquals("session=s1", requestHeader(socket.requests[2], "Cookie"))
        assertEquals("_=", requestBody(socket.requests[4]))
        assertNull(http.cookie("session"), "cookies go with the session")
        assertEquals(RouterRead.SessionExpired, client.read())
    }

    @Test
    fun `the REST login over HTTPS is encrypted`() = runTest {
        sockets.open(
            FakeRouterSocket(certificateSha256 = "ab")
                .reply(httpResponse(status = 503, body = "<HTML><body>Service Unavailable</body></HTML>", reason = "Service Unavailable"))
                .reply(httpResponse(status = 204, reason = "No Content")),
        )
        val client = client(scheme = RouterScheme.HTTPS)

        assertEquals(RouterResult.Success(Unit), client.login(credentials))
        assertFalse(client.isCleartextLogin)
    }

    @Test
    fun `maps REST login refusals`() = runTest {
        suspend fun restLogin(status: Int?): RouterResult<Unit> {
            val socket = FakeRouterSocket().reply(httpResponse(status = 404, reason = "Not Found"))
            if (status != null) socket.reply(httpResponse(status = status, reason = "Status"))
            sockets.open(socket)
            return client().login(credentials)
        }

        assertEquals(RouterResult.Failure(RouterError.WRONG_CREDENTIALS), restLogin(401))
        assertEquals(RouterResult.Failure(RouterError.WRONG_CREDENTIALS), restLogin(403))
        assertEquals(RouterResult.Failure(RouterError.UNSUPPORTED_FIRMWARE), restLogin(500))
        assertEquals(RouterResult.Failure(RouterError.UNREACHABLE), restLogin(null))
    }

    @Test
    fun `maps JSON-req read failures`() = runTest {
        suspend fun read(vararg bodies: String): RouterRead {
            sockets.open(socket(SagemcomFixtures.LOGIN_OK, *bodies))
            val client = client()
            client.login(credentials)
            return client.read()
        }

        assertEquals(RouterRead.SessionExpired, read(SagemcomFixtures.INVALID_SESSION))
        assertEquals(RouterRead.SessionExpired, read(SagemcomFixtures.LOGIN_WRONG))
        assertEquals(RouterRead.Failed(RouterError.LOCKED_OUT), read(SagemcomFixtures.replyError(SagemcomProtocol.LOGIN_RETRY)))
        assertEquals(RouterRead.Failed(RouterError.UNSUPPORTED_FIRMWARE), read("<html></html>"))
        assertEquals(RouterRead.Failed(RouterError.UNSUPPORTED_FIRMWARE), read(SagemcomFixtures.READ_NOTHING))
        assertEquals(RouterRead.Failed(RouterError.UNREACHABLE), read())
    }

    @Test
    fun `a session the router dropped starts over on the next login`() = runTest {
        val socket = with(SagemcomFixtures) { socket(LOGIN_OK, INVALID_SESSION, LOGIN_OK, READ_FIBRE) }
        sockets.open(socket)
        val client = client()
        client.login(credentials)

        assertEquals(RouterRead.SessionExpired, client.read())
        assertEquals(RouterResult.Success(Unit), client.login(credentials))
        assertIs<RouterRead.Data>(client.read())

        val requests = socket.requests.map(::jsonRequest)
        assertEquals(listOf(0, 1, 0, 1), requests.map { (it["id"] as JsonPrimitive).content.toInt() })
    }

    @Test
    fun `reading or logging out before logging in sends nothing`() = runTest {
        val socket = FakeRouterSocket()
        sockets.open(socket)
        val client = client()

        assertEquals(RouterRead.SessionExpired, client.read())
        client.logout()

        assertTrue(socket.written.isEmpty())
        assertTrue(sockets.connects.isEmpty())
    }

    @Test
    fun `maps REST read failures and falls back to hosts`() = runTest {
        suspend fun restRead(vararg replies: Pair<Int, String>): RouterRead {
            val socket = FakeRouterSocket()
                .reply(httpResponse(status = 404, reason = "Not Found"))
                .reply(httpResponse(status = 204, reason = "No Content"))
            replies.forEach { (status, body) ->
                socket.reply(httpResponse(status = status, body = body, reason = "Status"))
            }
            sockets.open(socket)
            val client = client()
            client.login(credentials)
            return client.read()
        }

        assertEquals(RouterRead.SessionExpired, restRead(401 to ""))
        assertEquals(RouterRead.Failed(RouterError.UNSUPPORTED_FIRMWARE), restRead(500 to ""))
        assertEquals(RouterRead.Failed(RouterError.UNREACHABLE), restRead())
        assertEquals(RouterRead.SessionExpired, restRead(200 to SagemcomFixtures.REST_DEVICE, 403 to ""), "home refused")

        val device = 200 to SagemcomFixtures.REST_DEVICE
        val hosts = 200 to SagemcomFixtures.REST_HOSTS
        val fromHosts = assertIs<RouterRead.Data>(restRead(device, 404 to "", hosts))
        assertEquals(4, fromHosts.snapshot.clients.size)

        val withoutLists = assertIs<RouterRead.Data>(restRead(device, 200 to SagemcomFixtures.REST_HOME_WITHOUT_LISTS, hosts))
        assertEquals(4, withoutLists.snapshot.clients.size)

        val noClients = assertIs<RouterRead.Data>(restRead(device, 500 to "", 401 to ""))
        assertTrue(noClients.snapshot.clients.isEmpty())
        assertEquals("F@ST5670", noClients.snapshot.info.model)
    }

    @Test
    fun `closing releases the connection`() = runTest {
        val socket = socket(SagemcomFixtures.LOGIN_OK)
        sockets.open(socket)
        val client = client()
        client.login(credentials)

        client.close()

        assertTrue(socket.isClosed)
    }

    private companion object {
        const val CNONCE = 4242
        const val SHA512_LOGIN_KEY =
            "4242f21b0617621dd5b42b61d4cb6d2a89a96f072eab487ff9b9a7201f97587b" +
                "49cf4d25383c815a53f14e6a4161433d917025c3b4880a4a6a8d09cd449b48c4"
        const val SHA512_READ_KEY =
            "a22c7148340d54904d68ef086597f87f93e86d3eacb3223c1e031cbc37e7b589" +
                "489844f53fbbe97c5c63008ca378866b000e7195b6a41fb7f93d91f7af031799"
    }
}
