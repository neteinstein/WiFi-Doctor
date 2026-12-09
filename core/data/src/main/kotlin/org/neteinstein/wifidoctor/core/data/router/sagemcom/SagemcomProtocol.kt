package org.neteinstein.wifidoctor.core.data.router.sagemcom

import java.security.MessageDigest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import org.neteinstein.wifidoctor.core.data.router.http.RouterHttpClient
import org.neteinstein.wifidoctor.core.model.RouterError
import org.neteinstein.wifidoctor.core.model.RouterPasswordHash

/** One action's outcome in a JSON-req reply: its error description and callback parameters. */
internal class SagemcomAction(val error: String?, val parameters: JsonObject?)

internal sealed interface SagemcomReply {
    /** The request went through; [actions] are in the order they were asked. */
    class Ok(val actions: List<SagemcomAction>) : SagemcomReply

    /** The session id or nonce is no longer valid: log in again. */
    data object InvalidSession : SagemcomReply

    class Error(val error: RouterError) : SagemcomReply
}

/**
 * The Sagemcom F@st "JSON-req" protocol: every request is a JSON document POSTed to
 * [ENDPOINT] as the `req` form field, authenticated by a hash chain over the password.
 *
 * Reproduced from the open-source python-sagemcom-api client (used by Home Assistant's
 * `sagemcom_fast` integration), https://github.com/iMicknl/python-sagemcom-api:
 *
 * - `passwordHash = H(password)`, `H` being MD5 or SHA-512 depending on the firmware, in hex;
 * - `credentialHash = H(user + ":" + serverNonce + ":" + passwordHash)`, the server nonce being empty
 *   until the login reply gives one;
 * - `authKey = H(credentialHash + ":" + requestId + ":" + cnonce + ":JSON:/cgi/json-req")`, with a
 *   request id counting from 0 and a fresh random client nonce per request.
 *
 * So the password itself never travels over the network.
 */
internal object SagemcomProtocol {
    const val ENDPOINT = "/cgi/json-req"

    /** The client nonce is a random integer below this bound, as the reference client draws it. */
    const val NONCE_BOUND = 500_000

    const val NO_ERROR = "XMO_NO_ERR"
    const val REQUEST_NO_ERROR = "XMO_REQUEST_NO_ERR"
    const val REQUEST_ACTION_ERROR = "XMO_REQUEST_ACTION_ERR"
    const val INVALID_SESSION = "XMO_INVALID_SESSION_ERR"
    const val AUTHENTICATION_ERROR = "XMO_AUTHENTICATION_ERR"
    const val ACCESS_RESTRICTION = "XMO_ACCESS_RESTRICTION_ERR"
    const val MAX_SESSION_COUNT = "XMO_MAX_SESSION_COUNT_ERR"
    const val LOGIN_RETRY = "XMO_LOGIN_RETRY_ERR"

    private val json = Json { ignoreUnknownKeys = true }

    fun hash(method: RouterPasswordHash, value: String): String {
        val algorithm = when (method) {
            RouterPasswordHash.MD5 -> "MD5"
            RouterPasswordHash.SHA512 -> "SHA-512"
        }
        return MessageDigest.getInstance(algorithm).digest(value.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
    }

    fun authKey(method: RouterPasswordHash, username: String, password: String, serverNonce: String, requestId: Long, cnonce: Int): String {
        val credentialHash = hash(method, "$username:$serverNonce:${hash(method, password)}")
        return hash(method, "$credentialHash:$requestId:$cnonce:JSON:$ENDPOINT")
    }

    /** The `logIn` action, with the session options the reference client sends. */
    fun loginAction(username: String): JsonObject = buildJsonObject {
        put("id", 0)
        put("method", "logIn")
        putJsonObject("parameters") {
            put("user", username)
            put("persistent", true)
            putJsonObject("session-options") {
                putJsonArray("nss") {
                    add(
                        buildJsonObject {
                            put("name", "gtw")
                            put("uri", "http://sagemcom.com/gateway-data")
                        },
                    )
                }
                put("language", "ident")
                putJsonObject("context-flags") {
                    put("get-content-name", true)
                    put("local-time", true)
                }
                put("capability-depth", 2)
                putJsonObject("capability-flags") {
                    put("name", true)
                    put("default-value", false)
                    put("restriction", true)
                    put("description", false)
                }
                put("time-format", "ISO_8601")
                put("write-only-string", "_XMO_WRITE_ONLY_")
                put("undefined-write-only-string", "_XMO_UNDEFINED_WRITE_ONLY_")
            }
        }
    }

    fun logoutAction(): JsonObject = buildJsonObject {
        put("id", 0)
        put("method", "logOut")
    }

    /** `getValue` actions, one per xpath, numbered in order. */
    fun getValueActions(xpaths: List<SagemcomXpath>): JsonArray = buildJsonArray {
        xpaths.forEachIndexed { index, xpath ->
            add(
                buildJsonObject {
                    put("id", index)
                    put("method", "getValue")
                    put("xpath", quoteXpath(xpath.path))
                    put("options", xpath.options)
                },
            )
        }
    }

    /** The form body of one request. */
    fun requestBody(requestId: Long, sessionId: Long, priority: Boolean, actions: JsonArray, cnonce: Int, authKey: String): String {
        val request = buildJsonObject {
            putJsonObject("request") {
                put("id", requestId)
                put("session-id", sessionId)
                put("priority", priority)
                put("actions", actions)
                put("cnonce", cnonce)
                put("auth-key", authKey)
            }
        }
        return "req=" + RouterHttpClient.formEncode(request.toString())
    }

    /** Percent-encodes an xpath like Python's `quote(xpath, "/=[]'@\"")`. */
    fun quoteXpath(xpath: String): String = buildString {
        xpath.toByteArray(Charsets.UTF_8).forEach { byte ->
            val char = (byte.toInt() and BYTE_MASK).toChar()
            if ((char.isLetterOrDigit() && char.code < ASCII_LIMIT) || char in XPATH_SAFE) append(char) else append("%%%02X".format(byte))
        }
    }

    fun parseReply(text: String): SagemcomReply? {
        val root = try {
            json.parseToJsonElement(text) as? JsonObject
        } catch (_: IllegalArgumentException) {
            null
        } ?: return null
        val reply = root["reply"] as? JsonObject ?: return null
        val description = (reply["error"] as? JsonObject)?.string("description")
        val actions = (reply["actions"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }.map { action ->
            val parameters = (action["callbacks"] as? JsonArray)?.firstOrNull()?.let {
                (it as? JsonObject)?.get("parameters")
            } as? JsonObject
            SagemcomAction((action["error"] as? JsonObject)?.string("description"), parameters)
        }
        requestError(description)?.let { return SagemcomReply.Error(it) }
        return when (description) {
            INVALID_SESSION -> SagemcomReply.InvalidSession
            null, REQUEST_NO_ERROR, REQUEST_ACTION_ERROR, "Ok" -> SagemcomReply.Ok(actions)
            else -> SagemcomReply.Error(RouterError.UNSUPPORTED_FIRMWARE)
        }
    }

    /** The error a failed login action stands for, or `null` when the action went through. */
    fun loginError(action: SagemcomAction?): RouterError? = when (action?.error) {
        NO_ERROR -> null
        null -> RouterError.UNSUPPORTED_FIRMWARE
        else -> requestError(action.error) ?: RouterError.UNSUPPORTED_FIRMWARE
    }

    private fun requestError(description: String?): RouterError? = when (description) {
        AUTHENTICATION_ERROR, ACCESS_RESTRICTION -> RouterError.WRONG_CREDENTIALS
        LOGIN_RETRY -> RouterError.LOCKED_OUT
        MAX_SESSION_COUNT -> RouterError.TOO_MANY_SESSIONS
        else -> null
    }

    private const val BYTE_MASK = 0xFF
    private const val ASCII_LIMIT = 0x80

    /** Unreserved characters plus the ones the reference client keeps as they are. */
    private const val XPATH_SAFE = "_.-~/=[]'@\""
}

/** One value to read, with the options the firmware expects for it. */
internal class SagemcomXpath(val path: String, val options: JsonObject = JsonObject(emptyMap()))

internal fun JsonObject.string(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull

internal fun JsonElement?.asArray(): List<JsonObject> = (this as? JsonArray)?.mapNotNull { it as? JsonObject }.orEmpty()

internal fun JsonElement?.asObject(): JsonObject? = this as? JsonObject

/** The `value` a `getValue` action returned. */
internal fun SagemcomAction.value(): JsonElement? = parameters?.get("value")

/** A trimmed, non-empty string value. */
internal fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }

internal fun JsonObject.long(key: String): Long? {
    val primitive = this[key] as? JsonPrimitive ?: return null
    return primitive.longOrNull ?: primitive.doubleOrNull?.toLong() ?: primitive.contentOrNull?.trim()?.toLongOrNull()
}

/** A value in tenths, as TR-181 gives DSL margins and attenuation. */
internal fun JsonObject.tenths(key: String): Double? = long(key)?.let { it / TENTHS }

private const val TENTHS = 10.0

internal fun JsonObject.bool(key: String): Boolean? {
    val primitive = this[key] as? JsonPrimitive ?: return null
    return primitive.booleanOrNull ?: when (primitive.contentOrNull?.trim()?.lowercase()) {
        "1", "true", "yes", "on", "enabled" -> true
        "0", "false", "no", "off", "disabled" -> false
        else -> null
    }
}
