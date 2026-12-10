package org.neteinstein.wifidoctor.core.data.router.sagemcom

import java.net.URLDecoder
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.Test
import org.neteinstein.wifidoctor.core.model.RouterError
import org.neteinstein.wifidoctor.core.model.RouterPasswordHash

/** Hashes are cross-checked against Python's `hashlib`, as the reference client computes them. */
class SagemcomProtocolTest {
    @Test
    fun `hashes in lowercase hex`() {
        assertEquals("5ebe2294ecd0e0f08eab7690d2a6ee69", SagemcomProtocol.hash(RouterPasswordHash.MD5, "secret"))
        assertEquals(
            "bd2b1aaf7ef4f09be9f52ce2d8d599674d81aa9d6a4421696dc4d93dd0619d68" +
                "2ce56b4d64a9ef097761ced99e0f67265b5f76085e5b0ee7ca4696b2ad6fe2b2",
            SagemcomProtocol.hash(RouterPasswordHash.SHA512, "secret"),
        )
    }

    @Test
    fun `chains the auth key like the reference client`() {
        assertEquals("c292147e7f408748d37dee8230ca3c19", SagemcomProtocol.authKey(RouterPasswordHash.MD5, "admin", "secret", "", 0, 4242))
        assertEquals(
            "8e8fe0a2dfd32cec7727e471dee3b949",
            SagemcomProtocol.authKey(RouterPasswordHash.MD5, "admin", "secret", "2618475920", 1, 4242),
        )
        assertEquals(
            "f32e2f88c70ecb59505ef8a2217526aa",
            SagemcomProtocol.authKey(RouterPasswordHash.MD5, "user", "pässword", "abc", 7, 123),
            "UTF-8 passwords",
        )
        assertEquals(
            "2528fd2d291774350f887b221d3acb6e57334598a23181d7500c427d7076e573" +
                "4cf311410c5f3ea1ac1edfe13966d897d3ae569ca3ce71fed94e2416dcb31f0f",
            SagemcomProtocol.authKey(RouterPasswordHash.SHA512, "user", "pässword", "abc", 7, 123),
        )
    }

    @Test
    fun `quotes xpaths like Python's quote with the reference client's safe characters`() {
        assertEquals(
            "Device/Hosts/Hosts[Alias='a%20b']%2B%C3%A9~\"@",
            SagemcomProtocol.quoteXpath("Device/Hosts/Hosts[Alias='a b']+é~\"@"),
        )
        assertEquals("Device/WiFi/Radios", SagemcomProtocol.quoteXpath("Device/WiFi/Radios"))
    }

    @Test
    fun `builds the login and logout actions`() {
        val login = SagemcomProtocol.loginAction("admin")
        assertEquals("logIn", login["method"]?.jsonPrimitive?.content)
        val parameters = login["parameters"]!!.jsonObject
        assertEquals("admin", parameters["user"]?.jsonPrimitive?.content)
        assertEquals("true", parameters["persistent"]?.jsonPrimitive?.content)
        assertEquals("gtw", parameters["session-options"]!!.jsonObject["nss"].asArray().single().string("name"))

        assertEquals("logOut", SagemcomProtocol.logoutAction()["method"]?.jsonPrimitive?.content)
    }

    @Test
    fun `numbers getValue actions and quotes their xpaths`() {
        val options = buildJsonObject { put("depth", 1) }
        val actions = SagemcomProtocol.getValueActions(listOf(SagemcomXpath("Device/DeviceInfo"), SagemcomXpath("Device/A B", options)))

        assertEquals(listOf("0", "1"), actions.map { it.jsonObject["id"]!!.jsonPrimitive.content })
        assertEquals(listOf("getValue", "getValue"), actions.map { it.jsonObject["method"]!!.jsonPrimitive.content })
        assertEquals("Device/A%20B", actions[1].jsonObject["xpath"]!!.jsonPrimitive.content)
        assertEquals(options, actions[1].jsonObject["options"])
        assertEquals(JsonObject(emptyMap()), actions[0].jsonObject["options"])
    }

    @Test
    fun `wraps actions in a form-encoded request`() {
        val body = SagemcomProtocol.requestBody(3, 99, priority = true, JsonArray(listOf(SagemcomProtocol.logoutAction())), 12, "key")

        assertTrue(body.startsWith("req="))
        val request = Json.parseToJsonElement(URLDecoder.decode(body.removePrefix("req="), "UTF-8")).jsonObject["request"]!!.jsonObject
        assertEquals(JsonPrimitive(3), request["id"])
        assertEquals(JsonPrimitive(99), request["session-id"])
        assertEquals(JsonPrimitive(true), request["priority"])
        assertEquals(JsonPrimitive(12), request["cnonce"])
        assertEquals(JsonPrimitive("key"), request["auth-key"])
        assertEquals("logOut", request["actions"].asArray().single().string("method"))
    }

    @Test
    fun `parses a reply's actions and callback parameters`() {
        val reply = assertIs<SagemcomReply.Ok>(SagemcomProtocol.parseReply(SagemcomFixtures.LOGIN_OK))
        val action = reply.actions.single()

        assertEquals(SagemcomProtocol.NO_ERROR, action.error)
        assertEquals("2618475920", action.parameters?.string("nonce"))
        assertNull(action.value())

        val read = assertIs<SagemcomReply.Ok>(SagemcomProtocol.parseReply(SagemcomFixtures.READ_FIBRE))
        assertEquals(8, read.actions.size)
        assertEquals("XMO_UNKNOWN_PATH_ERR", read.actions[7].error)
        assertNull(read.actions[7].parameters)
    }

    @Test
    fun `maps request errors`() {
        fun error(description: String) =
            (SagemcomProtocol.parseReply(SagemcomFixtures.replyError(description)) as? SagemcomReply.Error)?.error

        assertEquals(RouterError.WRONG_CREDENTIALS, error(SagemcomProtocol.AUTHENTICATION_ERROR))
        assertEquals(RouterError.WRONG_CREDENTIALS, error(SagemcomProtocol.ACCESS_RESTRICTION))
        assertEquals(RouterError.LOCKED_OUT, error(SagemcomProtocol.LOGIN_RETRY))
        assertEquals(RouterError.TOO_MANY_SESSIONS, error(SagemcomProtocol.MAX_SESSION_COUNT))
        assertEquals(RouterError.UNSUPPORTED_FIRMWARE, error("XMO_SOMETHING_ELSE_ERR"))
        assertEquals(SagemcomReply.InvalidSession, SagemcomProtocol.parseReply(SagemcomFixtures.INVALID_SESSION))
        listOf(SagemcomProtocol.REQUEST_NO_ERROR, SagemcomProtocol.REQUEST_ACTION_ERROR, "Ok").forEach {
            assertIs<SagemcomReply.Ok>(SagemcomProtocol.parseReply(SagemcomFixtures.replyError(it)), it)
        }
        assertIs<SagemcomReply.Ok>(SagemcomProtocol.parseReply("""{"reply":{"actions":[1,{"id":0}]}}"""))
    }

    @Test
    fun `ignores anything that is not a JSON-req reply`() {
        listOf("", "<html>Not found</html>", "[]", """{"error":1}""", """{"reply":[]}""").forEach {
            assertNull(SagemcomProtocol.parseReply(it), it)
        }
    }

    @Test
    fun `maps login action errors`() {
        fun action(error: String?) = SagemcomAction(error, null)

        assertNull(SagemcomProtocol.loginError(action(SagemcomProtocol.NO_ERROR)))
        assertEquals(RouterError.UNSUPPORTED_FIRMWARE, SagemcomProtocol.loginError(null))
        assertEquals(RouterError.UNSUPPORTED_FIRMWARE, SagemcomProtocol.loginError(action(null)))
        assertEquals(RouterError.WRONG_CREDENTIALS, SagemcomProtocol.loginError(action(SagemcomProtocol.AUTHENTICATION_ERROR)))
        assertEquals(RouterError.LOCKED_OUT, SagemcomProtocol.loginError(action(SagemcomProtocol.LOGIN_RETRY)))
        assertEquals(RouterError.UNSUPPORTED_FIRMWARE, SagemcomProtocol.loginError(action("XMO_OTHER_ERR")))
    }

    @Test
    fun `reads loosely typed TR-181 values`() {
        val json = Json.parseToJsonElement(
            """{"a":" text ","b":"  ","c":12,"d":"34","e":12.7,"f":"x","g":true,"h":"Enabled","i":"0","j":"maybe","k":{},"l":-62}""",
        ).jsonObject

        assertEquals("text", json.text("a"))
        assertNull(json.text("b"))
        assertNull(json.text("k"))
        assertEquals(12, json.long("c"))
        assertEquals(34, json.long("d"))
        assertEquals(12, json.long("e"))
        assertNull(json.long("f"))
        assertNull(json.long("missing"))
        assertEquals(-6.2, json.tenths("l"))
        assertEquals(true, json.bool("g"))
        assertEquals(true, json.bool("h"))
        assertEquals(false, json.bool("i"))
        assertNull(json.bool("j"))
        assertNull(json.bool("k"))
        assertNull(JsonPrimitive(1).asObject())
        assertTrue(JsonPrimitive(1).asArray().isEmpty())
    }
}
