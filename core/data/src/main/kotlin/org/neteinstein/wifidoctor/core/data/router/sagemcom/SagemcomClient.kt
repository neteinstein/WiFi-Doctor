package org.neteinstein.wifidoctor.core.data.router.sagemcom

import kotlin.random.Random
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import org.neteinstein.wifidoctor.core.data.router.RouterProtocolClient
import org.neteinstein.wifidoctor.core.data.router.RouterRead
import org.neteinstein.wifidoctor.core.data.router.http.RouterHttpClient
import org.neteinstein.wifidoctor.core.data.router.http.RouterHttpResponse
import org.neteinstein.wifidoctor.core.model.RouterCredentials
import org.neteinstein.wifidoctor.core.model.RouterError
import org.neteinstein.wifidoctor.core.model.RouterPasswordHash
import org.neteinstein.wifidoctor.core.model.RouterResult
import org.neteinstein.wifidoctor.core.model.RouterScheme

/**
 * Logs in to a Sagemcom F@st router and reads it, over the JSON-req API ([SagemcomProtocol]), or over
 * the `/api/v1` REST API of newer firmware when the JSON-req endpoint is missing, as the reference
 * client does. [passwordHash] `null` tries MD5 then SHA-512, since firmware differs and does not say.
 */
internal class SagemcomClient(
    private val http: RouterHttpClient,
    private val passwordHash: RouterPasswordHash?,
    private val random: Random = Random.Default,
) : RouterProtocolClient {
    private enum class Mode { JSON_REQ, REST }

    private var mode = Mode.JSON_REQ
    private var method = RouterPasswordHash.MD5
    private var credentials: RouterCredentials? = null
    private var requestId = -1L
    private var sessionId = 0L
    private var serverNonce = ""

    override val certificateSha256: String? get() = http.certificateSha256

    /** The REST login posts the password as a form field; JSON-req only ever sends hashes. */
    override val isCleartextLogin: Boolean
        get() = mode == Mode.REST && http.scheme == RouterScheme.HTTP

    override suspend fun login(credentials: RouterCredentials): RouterResult<Unit> {
        val methods = passwordHash?.let(::listOf) ?: RouterPasswordHash.entries
        var failure = RouterError.UNSUPPORTED_FIRMWARE
        for (candidate in methods) {
            when (val outcome = jsonReqLogin(candidate, credentials)) {
                LoginOutcome.LoggedIn -> {
                    mode = Mode.JSON_REQ
                    method = candidate
                    this.credentials = credentials
                    return RouterResult.Success(Unit)
                }

                // A wrong hash method looks like a wrong password (or no answer at all): try the next one.
                LoginOutcome.WrongCredentials -> failure = RouterError.WRONG_CREDENTIALS

                LoginOutcome.NoAnswer -> failure = if (failure == RouterError.WRONG_CREDENTIALS) failure else RouterError.UNREACHABLE

                LoginOutcome.NoEndpoint -> return restLogin(credentials)

                is LoginOutcome.Failed -> return RouterResult.Failure(outcome.error)
            }
        }
        return RouterResult.Failure(failure)
    }

    override suspend fun read(): RouterRead = when (mode) {
        Mode.JSON_REQ -> jsonReqRead()
        Mode.REST -> restRead()
    }

    override suspend fun logout() {
        if (credentials == null) return
        when (mode) {
            Mode.JSON_REQ -> send(SagemcomProtocol.logoutAction().let { JsonArray(listOf(it)) }, priority = false)
            Mode.REST -> http.postForm(REST_LOGOUT, listOf("_" to ""), retry = false)
        }
        reset()
        credentials = null
        http.clearCookies()
    }

    override fun close() = http.close()

    private sealed interface LoginOutcome {
        data object LoggedIn : LoginOutcome

        data object WrongCredentials : LoginOutcome

        /** No connection, or no answer in time (which some firmware does for a wrong hash method). */
        data object NoAnswer : LoginOutcome

        /** No JSON-req endpoint: newer, REST-only firmware. */
        data object NoEndpoint : LoginOutcome

        data class Failed(val error: RouterError) : LoginOutcome
    }

    private suspend fun jsonReqLogin(candidate: RouterPasswordHash, credentials: RouterCredentials): LoginOutcome {
        reset()
        method = candidate
        this.credentials = credentials
        val response = send(JsonArray(listOf(SagemcomProtocol.loginAction(credentials.username))), priority = true)
        this.credentials = null
        if (response == null) {
            return when {
                http.certificateMismatch -> LoginOutcome.Failed(RouterError.CERTIFICATE_CHANGED)
                http.wasUnreachable -> LoginOutcome.Failed(RouterError.UNREACHABLE)
                else -> LoginOutcome.NoAnswer
            }
        }
        if (isMissingEndpoint(response)) return LoginOutcome.NoEndpoint
        return when (val reply = SagemcomProtocol.parseReply(response.bodyText)) {
            null, SagemcomReply.InvalidSession -> LoginOutcome.Failed(RouterError.UNSUPPORTED_FIRMWARE)

            is SagemcomReply.Error ->
                if (reply.error == RouterError.WRONG_CREDENTIALS) LoginOutcome.WrongCredentials else LoginOutcome.Failed(reply.error)

            is SagemcomReply.Ok -> {
                val action = reply.actions.firstOrNull()
                when (val error = SagemcomProtocol.loginError(action)) {
                    null -> loggedIn(action?.parameters)
                    RouterError.WRONG_CREDENTIALS -> LoginOutcome.WrongCredentials
                    else -> LoginOutcome.Failed(error)
                }
            }
        }
    }

    /** The login reply's `id` and `nonce` become the session id and the server nonce of every later request. */
    private fun loggedIn(parameters: JsonObject?): LoginOutcome {
        val id = (parameters?.get("id") as? JsonPrimitive)?.contentOrNull?.toLongOrNull()
        val nonce = (parameters?.get("nonce") as? JsonPrimitive)?.contentOrNull
        if (id == null || nonce == null) return LoginOutcome.Failed(RouterError.UNSUPPORTED_FIRMWARE)
        sessionId = id
        serverNonce = nonce
        return LoginOutcome.LoggedIn
    }

    private suspend fun jsonReqRead(): RouterRead {
        if (credentials == null) return RouterRead.SessionExpired
        val response = send(SagemcomProtocol.getValueActions(SagemcomMapper.XPATHS), priority = false)
            ?: return RouterRead.Failed(http.failure())
        return when (val reply = SagemcomProtocol.parseReply(response.bodyText)) {
            null -> RouterRead.Failed(RouterError.UNSUPPORTED_FIRMWARE)

            SagemcomReply.InvalidSession -> RouterRead.SessionExpired.also { reset() }

            // A request the router no longer authenticates: the session drifted, a new login settles it.
            is SagemcomReply.Error ->
                if (reply.error == RouterError.WRONG_CREDENTIALS) RouterRead.SessionExpired else RouterRead.Failed(reply.error)

            is SagemcomReply.Ok -> {
                val values = SagemcomMapper.XPATHS.indices.map { reply.actions.getOrNull(it)?.value() }
                if (values.all { it == null }) {
                    RouterRead.Failed(RouterError.UNSUPPORTED_FIRMWARE)
                } else {
                    RouterRead.Data(SagemcomMapper.snapshot(values))
                }
            }
        }
    }

    private suspend fun send(actions: JsonArray, priority: Boolean): RouterHttpResponse? {
        val login = credentials ?: return null
        requestId += 1
        val cnonce = random.nextInt(SagemcomProtocol.NONCE_BOUND)
        val authKey = SagemcomProtocol.authKey(method, login.username, login.password, serverNonce, requestId, cnonce)
        val body = SagemcomProtocol.requestBody(requestId, sessionId, priority, actions, cnonce, authKey)
        // Not resent on a fresh connection: the router counts request ids, a replay would be refused anyway.
        return http.post(SagemcomProtocol.ENDPOINT, body.toByteArray(Charsets.UTF_8), RouterHttpClient.FORM_CONTENT_TYPE, retry = false)
    }

    private fun reset() {
        requestId = -1
        sessionId = 0
        serverNonce = ""
    }

    private suspend fun restLogin(credentials: RouterCredentials): RouterResult<Unit> {
        val response = http.postForm(REST_LOGIN, listOf("login" to credentials.username, "password" to credentials.password), retry = false)
            ?: return RouterResult.Failure(http.failure())
        return when (response.statusCode) {
            HTTP_OK, HTTP_NO_CONTENT -> {
                mode = Mode.REST
                this.credentials = credentials
                RouterResult.Success(Unit)
            }

            HTTP_UNAUTHORIZED, HTTP_FORBIDDEN -> RouterResult.Failure(RouterError.WRONG_CREDENTIALS)

            else -> RouterResult.Failure(RouterError.UNSUPPORTED_FIRMWARE)
        }
    }

    private suspend fun restRead(): RouterRead {
        if (credentials == null) return RouterRead.SessionExpired
        val device = restGet(REST_DEVICE)
        if (device is RestGet.Failed) return device.read
        val home = restGet(REST_HOME)
        if (home is RestGet.Failed && home.read != RouterRead.Failed(RouterError.UNSUPPORTED_FIRMWARE)) return home.read
        val homeClients = (home as? RestGet.Ok)?.let { SagemcomRestMapper.homeClients(it.json) }
        val clients = homeClients ?: when (val hosts = restGet(REST_HOSTS)) {
            is RestGet.Ok -> SagemcomRestMapper.hosts(hosts.json)
            is RestGet.Failed -> emptyList()
        }
        return RouterRead.Data(SagemcomRestMapper.snapshot((device as RestGet.Ok).json, clients))
    }

    private sealed interface RestGet {
        class Ok(val json: JsonElement?) : RestGet

        class Failed(val read: RouterRead) : RestGet
    }

    private suspend fun restGet(target: String): RestGet {
        val response = http.get(target) ?: return RestGet.Failed(RouterRead.Failed(http.failure()))
        return when (response.statusCode) {
            HTTP_OK -> RestGet.Ok(SagemcomRestMapper.parse(response.bodyText))
            HTTP_UNAUTHORIZED, HTTP_FORBIDDEN -> RestGet.Failed(RouterRead.SessionExpired)
            else -> RestGet.Failed(RouterRead.Failed(RouterError.UNSUPPORTED_FIRMWARE))
        }
    }

    /** What the reference client takes for "no JSON-req here": a 404, or an HTML page instead of JSON. */
    private fun isMissingEndpoint(response: RouterHttpResponse): Boolean {
        if (response.statusCode == HTTP_NOT_FOUND) return true
        if (response.statusCode == HTTP_OK) return false
        val text = response.bodyText.lowercase()
        return "<html" in text || "service unavailable" in text
    }

    private companion object {
        const val REST_LOGIN = "/api/v1/login"
        const val REST_LOGOUT = "/api/v1/logout"
        const val REST_DEVICE = "/api/v1/device"
        const val REST_HOME = "/api/v1/home"
        const val REST_HOSTS = "/api/v1/hosts"
        const val HTTP_OK = 200
        const val HTTP_NO_CONTENT = 204
        const val HTTP_UNAUTHORIZED = 401
        const val HTTP_FORBIDDEN = 403
        const val HTTP_NOT_FOUND = 404
    }
}
