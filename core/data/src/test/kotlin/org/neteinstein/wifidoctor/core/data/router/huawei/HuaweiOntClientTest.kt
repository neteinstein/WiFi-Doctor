package org.neteinstein.wifidoctor.core.data.router.huawei

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.neteinstein.wifidoctor.core.data.router.ReceivedRequest
import org.neteinstein.wifidoctor.core.data.router.RouterRead
import org.neteinstein.wifidoctor.core.data.router.ScriptedHttpRouter
import org.neteinstein.wifidoctor.core.data.router.http.RouterHttpClient
import org.neteinstein.wifidoctor.core.data.router.httpResponse
import org.neteinstein.wifidoctor.core.model.RouterAccessType
import org.neteinstein.wifidoctor.core.model.RouterCredentials
import org.neteinstein.wifidoctor.core.model.RouterError
import org.neteinstein.wifidoctor.core.model.RouterResult
import org.neteinstein.wifidoctor.core.model.RouterScheme
import org.neteinstein.wifidoctor.core.model.WifiBand

class HuaweiOntClientTest {
    private val credentials = RouterCredentials("vodafone", "secret")

    /** An ONT that checks its login the way the firmware does: token, Base64 password and cookie on one connection. */
    private class FakeOnt(
        var password: String = "secret",
        var failurePage: String = LOGIN_PAGE,
        val pages: MutableMap<String, String?> = mutableMapOf(),
    ) {
        var token = "a1B2c3D4e5F6a7B8"

        /** Some firmwares start GetRandCount.asp's answer with a UTF-8 byte order mark. */
        var tokenPrefix = ""
        private var tokenConnection = -1
        val loginForms = mutableListOf<Map<String, String>>()
        val loginCookies = mutableListOf<String?>()

        fun handle(request: ReceivedRequest): ByteArray? = when ("${request.method} ${request.target}") {
            "POST /asp/GetRandCount.asp" -> {
                tokenConnection = request.connection
                httpResponse(body = "$tokenPrefix$token\r\n")
            }

            "POST /login.cgi" -> {
                val form = request.form()
                loginForms += form
                loginCookies += request.header("Cookie")
                val expected = java.util.Base64.getEncoder().encodeToString(password.toByteArray())
                val accepted = request.connection == tokenConnection && form["x.X_HW_Token"] == token && form["PassWord"] == expected
                if (accepted) {
                    httpResponse(body = "<script>window.location='/index.asp';</script>", headers = listOf("Set-Cookie" to SESSION_COOKIE))
                } else {
                    httpResponse(body = "<script>window.location='/';</script>")
                }
            }

            "GET /" -> httpResponse(body = failurePage)

            "POST /logout.cgi?RequestFile=html/logout.html" -> httpResponse(body = "")

            else -> if ("${request.method} ${request.target}" in pages) {
                pages["${request.method} ${request.target}"]?.let { httpResponse(body = it) }
            } else {
                httpResponse(404, "Not Found")
            }
        }
    }

    private fun router(ont: FakeOnt) = ScriptedHttpRouter(handler = ont::handle)

    private fun client(
        router: ScriptedHttpRouter,
        vararg schemes: RouterScheme = arrayOf(RouterScheme.HTTP),
        pin: String? = null,
        fallback: Boolean = true,
    ) = HuaweiOntClient(schemes.map { RouterHttpClient(router, "192.168.1.1", it, pinnedSha256 = pin) }, allowFallback = fallback)

    @Test
    fun `logs in with the connection's token, the Base64 password and the language cookie, then logs out`() = runTest {
        val ont = FakeOnt()
        val router = router(ont)
        val client = client(router)

        assertEquals(RouterResult.Success(Unit), client.login(credentials))

        assertEquals(
            listOf("POST /asp/GetRandCount.asp", "POST /login.cgi", "POST /logout.cgi?RequestFile=html/logout.html"),
            router.paths(),
        )
        assertEquals(
            mapOf("UserName" to "vodafone", "PassWord" to "c2VjcmV0", "Language" to "english", "x.X_HW_Token" to ont.token),
            ont.loginForms.single(),
        )
        assertEquals("Cookie=body:Language:english:id=-1", ont.loginCookies.single())
        assertEquals("Cookie=sid=5f3e2a:Language:english:id=1", router.requests.last().header("Cookie"))
        assertEquals(listOf(80), router.connections.map { it.second }.distinct())
        assertTrue(client.isCleartextLogin)
        assertNull(client.certificateSha256)
    }

    @Test
    fun `reads every page in one session per poll`() = runTest {
        val ont = FakeOnt(
            pages = mutableMapOf(
                "GET /html/amp/wlanbasic/WlanBasic.asp" to HuaweiFixtures.WLAN_BASIC,
                "POST /html/bbsp/common/GetLanUserDevInfo.asp" to HuaweiFixtures.LAN_USER_DEVICES,
                "GET /html/bbsp/status/Status_ptvdf.asp" to HuaweiFixtures.VODAFONE_STATUS,
                "GET /html/amp/opticinfo/newvdfopticinfo.asp" to HuaweiFixtures.VODAFONE_OPTIC,
            ),
        )
        val router = router(ont)
        val client = client(router)
        client.login(credentials)
        router.requests.clear()

        val read = assertIs<RouterRead.Data>(client.read())

        val snapshot = read.snapshot
        assertEquals("HG8247X6-8N", snapshot.info.model)
        assertEquals(listOf(WifiBand.GHZ_2_4, WifiBand.GHZ_5), snapshot.radios.map { it.band })
        assertEquals(4, snapshot.clients.size)
        // SSID2 sits on 2.4 GHz on this router, by its own WLAN page.
        assertEquals(WifiBand.GHZ_2_4, snapshot.clients.first { it.name == "Living room TV" }.band)
        assertEquals(RouterAccessType.FIBRE, snapshot.line?.accessType)
        assertEquals(-19.52, snapshot.line?.opticalRxDbm)
        assertEquals(
            listOf(
                "POST /asp/GetRandCount.asp",
                "POST /login.cgi",
                "GET /html/amp/wlanbasic/WlanBasic.asp",
                "POST /html/bbsp/common/GetLanUserDevInfo.asp",
                "GET /html/bbsp/status/Status_ptvdf.asp",
                "GET /html/amp/opticinfo/newvdfopticinfo.asp",
                "POST /logout.cgi?RequestFile=html/logout.html",
            ),
            router.paths(),
        )
    }

    @Test
    fun `falls back to the generic pages and remembers where each page was found`() = runTest {
        val ont = FakeOnt(
            pages = mutableMapOf(
                "GET /html/bbsp/common/getLanUserDevInfo_ptvdf.asp" to HuaweiFixtures.VODAFONE_USER_DEVICES,
                "GET /html/ssmp/deviceinfo/deviceinfo.asp" to HuaweiFixtures.DEVICE_INFO,
                "GET /html/amp/opticinfo/opticinfo.asp" to HuaweiFixtures.OPTIC,
            ),
        )
        val router = router(ont)
        val client = client(router)
        client.login(credentials)

        val first = assertIs<RouterRead.Data>(client.read()).snapshot
        router.requests.clear()
        val second = assertIs<RouterRead.Data>(client.read()).snapshot

        assertEquals(first, second)
        assertEquals("HG8245H", first.info.model)
        assertEquals(86_400, first.info.uptimeSeconds)
        assertEquals(listOf("laptop"), first.clients.map { it.name })
        assertEquals(false, first.line?.isUp)
        assertEquals(emptyList(), first.radios)
        val paths = router.paths()
        assertFalse("POST /html/bbsp/common/GetLanUserDevInfo.asp" in paths)
        assertFalse("GET /html/amp/opticinfo/newvdfopticinfo.asp" in paths)
        assertTrue("GET /html/bbsp/common/getLanUserDevInfo_ptvdf.asp" in paths)
        assertTrue("GET /html/amp/opticinfo/opticinfo.asp" in paths)
    }

    @Test
    fun `an empty device list is a page found, with no clients`() = runTest {
        val ont = FakeOnt(
            pages = mutableMapOf(
                "POST /html/bbsp/common/GetLanUserDevInfo.asp" to "var UserDevinfo = new Array(null);",
                "GET /html/bbsp/status/Status_ptvdf.asp" to HuaweiFixtures.VODAFONE_STATUS,
            ),
        )
        val router = router(ont)
        val client = client(router)
        client.login(credentials)

        val snapshot = assertIs<RouterRead.Data>(client.read()).snapshot

        assertEquals(emptyList(), snapshot.clients)
        assertFalse("GET /html/bbsp/common/getLanUserDevInfo_ptvdf.asp" in router.paths())
    }

    @Test
    fun `a router without any known page is unsupported firmware`() = runTest {
        val client = client(router(FakeOnt()))
        client.login(credentials)

        assertEquals(RouterRead.Failed(RouterError.UNSUPPORTED_FIRMWARE), client.read())
    }

    @Test
    fun `a page that gets no answer ends the read as unreachable`() = runTest {
        val ont = FakeOnt(pages = mutableMapOf("GET /html/amp/wlanbasic/WlanBasic.asp" to null))
        val router = router(ont)
        val client = client(router)
        client.login(credentials)
        router.requests.clear()

        assertEquals(RouterRead.Failed(RouterError.UNREACHABLE), client.read())
        assertFalse(router.paths().any { "GetLanUserDevInfo" in it })
    }

    @Test
    fun `a rejected password is reported once, never retried`() = runTest {
        val ont = FakeOnt(password = "other", failurePage = "var FailStat = '1'; var LockLeftTime = '0';")
        val router = router(ont)
        val client = client(router)

        assertEquals(RouterResult.Failure(RouterError.WRONG_CREDENTIALS), client.login(credentials))

        assertEquals(1, ont.loginForms.size)
        assertFalse(router.paths().any { "logout" in it })
        assertEquals(RouterRead.SessionExpired, client.read())
    }

    @Test
    fun `the login page tells a lock-out, a busy session and an unknown answer apart`() = runTest {
        suspend fun failure(page: String): RouterResult<Unit> =
            client(router(FakeOnt(password = "other", failurePage = page))).login(credentials)

        assertEquals(RouterResult.Failure(RouterError.LOCKED_OUT), failure("var FailStat = '1'; var LockLeftTime = '57';"))
        assertEquals(RouterResult.Failure(RouterError.TOO_MANY_SESSIONS), failure(LOGIN_PAGE))
        assertEquals(RouterResult.Failure(RouterError.UNSUPPORTED_FIRMWARE), failure("<html>Welcome</html>"))
    }

    @Test
    fun `strips a byte order mark from the token`() = runTest {
        val ont = FakeOnt().apply { tokenPrefix = "\uFEFF" }

        assertEquals(RouterResult.Success(Unit), client(router(ont)).login(credentials))
        assertEquals(ont.token, ont.loginForms.single()["x.X_HW_Token"])
    }

    @Test
    fun `no usable token is unsupported firmware`() = runTest {
        val ont = FakeOnt().apply { token = "short" }

        assertEquals(RouterResult.Failure(RouterError.UNSUPPORTED_FIRMWARE), client(router(ont)).login(credentials))
        val noToken = ScriptedHttpRouter { httpResponse(404, "Not Found") }
        assertEquals(RouterResult.Failure(RouterError.UNSUPPORTED_FIRMWARE), client(noToken).login(credentials))
    }

    @Test
    fun `a router that answers nothing is unreachable`() = runTest {
        val router = ScriptedHttpRouter { null }
        assertEquals(RouterResult.Failure(RouterError.UNREACHABLE), client(router).login(credentials))

        val refused = router(FakeOnt()).apply { unreachablePorts += 80 }
        assertEquals(RouterResult.Failure(RouterError.UNREACHABLE), client(refused).login(credentials))
    }

    @Test
    fun `the failure page itself getting no answer is unreachable`() = runTest {
        val ont = FakeOnt(password = "other")
        val router = ScriptedHttpRouter { request -> if (request.target == "/") null else ont.handle(request) }

        assertEquals(RouterResult.Failure(RouterError.UNREACHABLE), client(router).login(credentials))
    }

    @Test
    fun `over HTTPS the certificate is kept and the login is not in clear`() = runTest {
        val router = router(FakeOnt())
        val client = client(router, RouterScheme.HTTPS, RouterScheme.HTTP)

        assertEquals(RouterResult.Success(Unit), client.login(credentials))

        assertFalse(client.isCleartextLogin)
        assertEquals("ab".repeat(32), client.certificateSha256)
        assertEquals(listOf(443), router.connections.map { it.second }.distinct())
    }

    @Test
    fun `falls back to HTTP only when HTTPS cannot be reached`() = runTest {
        val router = router(FakeOnt()).apply { unreachablePorts += 443 }
        val client = client(router, RouterScheme.HTTPS, RouterScheme.HTTP)

        assertEquals(RouterResult.Success(Unit), client.login(credentials))

        assertTrue(client.isCleartextLogin)
        assertEquals(listOf(443, 80), router.connections.map { it.second }.distinct())
    }

    @Test
    fun `never falls back after HTTPS answered, even with a wrong password`() = runTest {
        val router = router(FakeOnt(password = "other", failurePage = "var FailStat = '1';"))
        val client = client(router, RouterScheme.HTTPS, RouterScheme.HTTP)

        assertEquals(RouterResult.Failure(RouterError.WRONG_CREDENTIALS), client.login(credentials))

        assertEquals(listOf(443), router.connections.map { it.second }.distinct())
    }

    @Test
    fun `with a pinned certificate it never falls back to HTTP`() = runTest {
        val router = router(FakeOnt()).apply { unreachablePorts += 443 }
        val client = client(router, RouterScheme.HTTPS, RouterScheme.HTTP, pin = "ab".repeat(32), fallback = false)

        assertEquals(RouterResult.Failure(RouterError.UNREACHABLE), client.login(credentials))

        assertEquals(listOf(443), router.connections.map { it.second }.distinct())
    }

    @Test
    fun `another certificate than the pinned one is reported and nothing is sent`() = runTest {
        val router = router(FakeOnt())
        val client = client(router, RouterScheme.HTTPS, RouterScheme.HTTP, pin = "cd".repeat(32), fallback = false)

        assertEquals(RouterResult.Failure(RouterError.CERTIFICATE_CHANGED), client.login(credentials))

        assertEquals(emptyList(), router.requests)
    }

    @Test
    fun `a password changed since the login fails the next read`() = runTest {
        val ont = FakeOnt()
        val client = client(router(ont))
        client.login(credentials)
        ont.password = "changed"
        ont.failurePage = "var FailStat = '1';"

        assertEquals(RouterRead.Failed(RouterError.WRONG_CREDENTIALS), client.read())
    }

    @Test
    fun `after logout a read asks for a new login, and close releases the connections`() = runTest {
        val router = router(FakeOnt())
        val client = client(router)
        client.login(credentials)

        client.logout()
        client.close()

        assertEquals(RouterRead.SessionExpired, client.read())
    }

    private companion object {
        const val SESSION_COOKIE = "Cookie=sid=5f3e2a:Language:english:id=1;path=/"
        const val LOGIN_PAGE = """<form id="loginform" action="login.cgi"><input id="txt_Username"><input id="txt_Password"></form>"""
    }
}
