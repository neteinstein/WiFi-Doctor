package org.neteinstein.wifidoctor.core.data.router

import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.neteinstein.wifidoctor.core.data.router.altice.AlticeTelnetClient
import org.neteinstein.wifidoctor.core.data.router.huawei.HuaweiOntClient
import org.neteinstein.wifidoctor.core.data.router.sagemcom.SagemcomClient
import org.neteinstein.wifidoctor.core.model.InternetProvider
import org.neteinstein.wifidoctor.core.model.RouterCredentials
import org.neteinstein.wifidoctor.core.model.RouterError
import org.neteinstein.wifidoctor.core.model.RouterFamily
import org.neteinstein.wifidoctor.core.model.RouterModel
import org.neteinstein.wifidoctor.core.model.RouterResult
import org.neteinstein.wifidoctor.core.model.RouterScheme

class DefaultRouterClientFactoryTest {
    private val pin = "cd".repeat(32)
    private val credentials = RouterCredentials("admin", "secret")

    private fun model(family: RouterFamily, vararg schemes: RouterScheme) =
        RouterModel("test", InternetProvider.NOS, "Test router", "T1", family, schemes = schemes.toList())

    @Test
    fun `Sagemcom routers get the JSON-req client, pinned over HTTPS`() {
        val factory = DefaultRouterClientFactory(ScriptedHttpRouter { null })

        val https = factory.create(model(RouterFamily.SAGEMCOM_JSON, RouterScheme.HTTPS), "192.168.1.1", pin)
        val http = factory.create(model(RouterFamily.SAGEMCOM_JSON), "192.168.1.1", pin)

        assertEquals(pin, assertIs<SagemcomClient>(https).certificateSha256)
        assertNull(assertIs<SagemcomClient>(http).certificateSha256)
    }

    @Test
    fun `Huawei routers try each scheme, falling back to HTTP only without a pin`() = runTest {
        val router = ScriptedHttpRouter { null }.apply { unreachablePorts += 443 }
        val factory = DefaultRouterClientFactory(router)
        val model = model(RouterFamily.HUAWEI_ONT, RouterScheme.HTTPS, RouterScheme.HTTP)

        val unpinned = assertIs<HuaweiOntClient>(factory.create(model, "192.168.1.1", null))
        assertEquals(RouterResult.Failure(RouterError.UNREACHABLE), unpinned.login(credentials))
        assertEquals(listOf(443, 80), router.connections.map { it.second })

        router.connections.clear()
        val pinned = assertIs<HuaweiOntClient>(factory.create(model, "192.168.1.1", pin))
        assertEquals(pin, pinned.certificateSha256)
        assertEquals(RouterResult.Failure(RouterError.UNREACHABLE), pinned.login(credentials))
        assertEquals(listOf(443), router.connections.map { it.second })
    }

    @Test
    fun `a Huawei model without schemes is reached over HTTP`() = runTest {
        val router = ScriptedHttpRouter { null }
        val client = DefaultRouterClientFactory(router).create(model(RouterFamily.HUAWEI_ONT), "192.168.1.1", null)
        assertIs<HuaweiOntClient>(client)

        client.login(credentials)

        assertEquals(listOf("192.168.1.1" to 80), router.connections.map { it.first to it.second })
        assertNull(router.connections.single().third)
    }

    @Test
    fun `FiberGateways get the Telnet client, at the given address`() = runTest {
        val router = ScriptedHttpRouter { null }

        val client = DefaultRouterClientFactory(router).create(model(RouterFamily.ALTICE_TELNET), "192.168.1.254", null)
        assertIs<AlticeTelnetClient>(client)
        client.login(credentials)

        assertEquals(listOf("192.168.1.254" to 23), router.connections.map { it.first to it.second })
    }

    @Test
    fun `unsupported routers get no client`() {
        assertNull(DefaultRouterClientFactory(ScriptedHttpRouter { null }).create(model(RouterFamily.UNSUPPORTED), "192.168.1.1", null))
    }
}
