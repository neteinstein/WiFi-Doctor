package org.neteinstein.wifidoctor.core.data.router.huawei

import java.util.Base64
import org.neteinstein.wifidoctor.core.data.router.RouterProtocolClient
import org.neteinstein.wifidoctor.core.data.router.RouterRead
import org.neteinstein.wifidoctor.core.data.router.http.RouterHttpClient
import org.neteinstein.wifidoctor.core.model.RouterCredentials
import org.neteinstein.wifidoctor.core.model.RouterError
import org.neteinstein.wifidoctor.core.model.RouterInfo
import org.neteinstein.wifidoctor.core.model.RouterResult
import org.neteinstein.wifidoctor.core.model.RouterScheme
import org.neteinstein.wifidoctor.core.model.RouterSnapshot
import org.neteinstein.wifidoctor.core.model.WifiBand

/**
 * Logs in to a Huawei EchoLife / OptiXstar ONT's web page, as its own login page does:
 *
 * 1. `POST /asp/GetRandCount.asp` returns a one-time token, bound to the TCP connection it came on;
 * 2. `POST /login.cgi` on that same connection with `UserName`, `PassWord` (Base64 of the password,
 *    which is no protection: over HTTP the password is as readable as the router's own page sends it),
 *    `Language` and `x.X_HW_Token`, plus the cookie `Cookie=body:Language:…:id=-1`;
 * 3. the session comes back as a cookie literally named `Cookie` (`Cookie=sid=…`), sent back verbatim.
 *
 * These routers keep one admin session at a time and lock logins after a few wrong passwords, so the
 * client logs in, reads and logs out on every poll, never holding the session (which would lock the
 * user out of the router's own page), and never tries a rejected password again.
 *
 * [clients] are the schemes to try in order (HTTPS first on the models that serve it); the next one only
 * when the previous one cannot be connected to at all, and only when [allowFallback] (no pinned
 * certificate: once a router was seen over HTTPS, the app never falls back to sending the password in clear).
 */
internal class HuaweiOntClient(private val clients: List<RouterHttpClient>, private val allowFallback: Boolean = true) :
    RouterProtocolClient {
    private var http: RouterHttpClient = clients.first()
    private var credentials: RouterCredentials? = null
    private val pages = mutableMapOf<Page, String>()

    /** Whether a request of the current read got no answer at all; the rest of the read is skipped. */
    private var lostConnection = false

    override val certificateSha256: String? get() = http.certificateSha256

    override val isCleartextLogin: Boolean get() = http.scheme == RouterScheme.HTTP

    override suspend fun login(credentials: RouterCredentials): RouterResult<Unit> {
        val candidates = if (allowFallback) clients else clients.take(1)
        var result: RouterResult<Unit> = RouterResult.Failure(RouterError.UNREACHABLE)
        for (candidate in candidates) {
            http = candidate
            result = session(credentials)
            val unreachable = result is RouterResult.Failure && result.error == RouterError.UNREACHABLE && candidate.wasUnreachable
            if (!unreachable) break
        }
        if (result is RouterResult.Success) {
            this.credentials = credentials
            endSession()
        }
        return result
    }

    override suspend fun read(): RouterRead {
        val login = credentials ?: return RouterRead.SessionExpired
        val opened = session(login)
        if (opened is RouterResult.Failure) return RouterRead.Failed(opened.error)
        return try {
            readPages()
        } finally {
            endSession()
        }
    }

    /** Nothing to do: no session is held between reads. */
    override suspend fun logout() {
        credentials = null
    }

    override fun close() = clients.forEach { it.close() }

    private suspend fun session(credentials: RouterCredentials): RouterResult<Unit> {
        http.clearCookies()
        // A fresh connection, so the token and the login share it.
        http.close()
        val tokenResponse = http.post(TOKEN, ByteArray(0), RouterHttpClient.FORM_CONTENT_TYPE, retry = false)
            ?: return RouterResult.Failure(http.failure())
        val token = tokenResponse.bodyText.trim('\uFEFF', ' ', '\r', '\n', '\t')
        if (tokenResponse.statusCode != HTTP_OK || token.isEmpty() || !TOKEN_PATTERN.matches(token)) {
            return RouterResult.Failure(RouterError.UNSUPPORTED_FIRMWARE)
        }
        http.setCookie(SESSION_COOKIE, "body:Language:$LANGUAGE:id=-1")
        val password = Base64.getEncoder().encodeToString(credentials.password.toByteArray(Charsets.UTF_8))
        val fields = listOf("UserName" to credentials.username, "PassWord" to password, "Language" to LANGUAGE, "x.X_HW_Token" to token)
        http.postForm(LOGIN, fields, retry = false) ?: return RouterResult.Failure(http.failure())
        if (http.cookie(SESSION_COOKIE)?.startsWith("sid=") == true) return RouterResult.Success(Unit)
        http.clearCookies()
        // No session: the login page says why.
        val page = http.get("/")?.bodyText ?: return RouterResult.Failure(http.failure())
        return RouterResult.Failure(
            when {
                LOCKED.containsMatchIn(page) -> RouterError.LOCKED_OUT
                FAILED.containsMatchIn(page) -> RouterError.WRONG_CREDENTIALS
                LOGIN_FORM.containsMatchIn(page) -> RouterError.TOO_MANY_SESSIONS
                else -> RouterError.UNSUPPORTED_FIRMWARE
            },
        )
    }

    private suspend fun endSession() {
        if (http.cookie(SESSION_COOKIE) != null) http.post(LOGOUT, ByteArray(0), RouterHttpClient.FORM_CONTENT_TYPE, retry = false)
        http.clearCookies()
        http.close()
    }

    private suspend fun readPages(): RouterRead {
        lostConnection = false
        val bandOf = mutableMapOf<Int, WifiBand>()
        val radios = HuaweiMapper.radios(page(Page.WLAN) { HuaweiJs.calls(it, "stWlanWifi").isNotEmpty() }, bandOf)
        val clients = HuaweiMapper.clients(page(Page.DEVICES) { hasDevices(it) }, bandOf)
        val vodafoneInfo = page(Page.STATUS) { HuaweiJs.calls(it, "stDeviceInfo").isNotEmpty() }
        val info = HuaweiMapper.info(vodafoneInfo, HuaweiMapper.VODAFONE_DEVICE_INFO_FIELDS)
            ?: HuaweiMapper.info(
                page(Page.DEVICE_INFO) {
                    HuaweiJs.calls(it, "stDeviceInfo").isNotEmpty()
                },
                HuaweiMapper.DEVICE_INFO_FIELDS,
            )
        val line = HuaweiMapper.line(page(Page.OPTIC) { HuaweiJs.calls(it, "stOpticInfo").isNotEmpty() })
        if (lostConnection) return RouterRead.Failed(http.failure())
        if (info == null && clients == null && radios.isEmpty() && line == null) return RouterRead.Failed(RouterError.UNSUPPORTED_FIRMWARE)
        return RouterRead.Data(
            RouterSnapshot(
                info = info ?: RouterInfo(manufacturer = MANUFACTURER),
                line = line,
                radios = radios,
                clients = clients.orEmpty(),
            ),
        )
    }

    /**
     * The first of a page's known locations whose body [parses], remembered for the next polls;
     * `null` when none does. Bodies are dropped as soon as they are parsed: some pages also hold
     * settings the app has no use for, such as Wi-Fi keys.
     */
    private suspend fun page(page: Page, parses: (String) -> Boolean): String? {
        if (lostConnection) return null
        val known = pages[page]
        val paths = if (known != null) listOf(known) else page.paths
        for ((method, path) in paths.map { it.split(' ', limit = 2).let { parts -> parts[0] to parts[1] } }) {
            val response = if (method == "POST") {
                http.post(path, ByteArray(0), RouterHttpClient.FORM_CONTENT_TYPE)
            } else {
                http.get(path)
            }
            if (response == null) {
                lostConnection = true
                return null
            }
            val body = response.bodyText.removePrefix("\uFEFF")
            if (response.statusCode == HTTP_OK && parses(body)) {
                pages[page] = "$method $path"
                return body
            }
        }
        return null
    }

    private fun hasDevices(page: String): Boolean =
        HuaweiJs.calls(page, "USERDevice").isNotEmpty() || HuaweiJs.calls(page, "USERDeviceNew").isNotEmpty() ||
            EMPTY_DEVICES.containsMatchIn(page)

    /** Where each kind of data lives: Vodafone Portugal's pages first, then the generic Huawei ones. */
    private enum class Page(val paths: List<String>) {
        WLAN(listOf("GET /html/amp/wlanbasic/WlanBasic.asp")),
        DEVICES(listOf("POST /html/bbsp/common/GetLanUserDevInfo.asp", "GET /html/bbsp/common/getLanUserDevInfo_ptvdf.asp")),
        STATUS(listOf("GET /html/bbsp/status/Status_ptvdf.asp")),
        DEVICE_INFO(listOf("GET /html/ssmp/deviceinfo/deviceinfo.asp")),
        OPTIC(listOf("GET /html/amp/opticinfo/newvdfopticinfo.asp", "GET /html/amp/opticinfo/opticinfo.asp")),
    }

    private companion object {
        const val TOKEN = "/asp/GetRandCount.asp"
        const val LOGIN = "/login.cgi"
        const val LOGOUT = "/logout.cgi?RequestFile=html/logout.html"
        const val SESSION_COOKIE = "Cookie"
        const val LANGUAGE = "english"
        const val MANUFACTURER = "Huawei"
        const val HTTP_OK = 200
        val TOKEN_PATTERN = Regex("[0-9A-Za-z]{8,128}")
        val LOCKED = Regex("""var\s+LockLeftTime\s*=\s*'[1-9]""")
        val FAILED = Regex("""var\s+FailStat\s*=\s*'1'""")
        val LOGIN_FORM = Regex("""login\.cgi|txt_Username|txt_Password""", RegexOption.IGNORE_CASE)
        val EMPTY_DEVICES = Regex("""new\s+Array\s*\(\s*null\s*\)""")
    }
}
