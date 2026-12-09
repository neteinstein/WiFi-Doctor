package org.neteinstein.wifidoctor.core.model

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import org.junit.Test

class RouterTest {
    @Test
    fun `credentials never print the password`() {
        val credentials = RouterCredentials("vodafone", "hunter2")

        assertEquals("RouterCredentials(username=vodafone, password=***)", credentials.toString())
        assertFalse("hunter2" in credentials.toString())
        assertFalse("hunter2" in SavedRouterLogin("id", null, credentials).toString())
    }

    @Test
    fun `credentials compare by value`() {
        assertEquals(RouterCredentials("a", "b"), RouterCredentials("a", "b"))
        assertEquals(RouterCredentials("a", "b").hashCode(), RouterCredentials("a", "b").hashCode())
        assertNotEquals(RouterCredentials("a", "b"), RouterCredentials("a", "c"))
        assertNotEquals(RouterCredentials("a", "b"), RouterCredentials("x", "b"))
        assertFalse(RouterCredentials("a", "b").equals("a"))
    }

    @Test
    fun `only unsupported families are unsupported`() {
        RouterFamily.entries.forEach { family ->
            val model = RouterModel("id", InternetProvider.NOS, "Router", "", family)
            assertEquals(family != RouterFamily.UNSUPPORTED, model.isSupported, family.name)
        }
    }

    @Test
    fun `the plain web page is the default way in`() {
        val model = RouterModel("id", InternetProvider.MEO, "Router", "", RouterFamily.SAGEMCOM_JSON)

        assertEquals(listOf(RouterScheme.HTTP), model.schemes)
        assertTrue(model.isProtocolConfirmed)
        assertEquals(443, RouterScheme.HTTPS.defaultPort)
        assertEquals(80, RouterScheme.HTTP.defaultPort)
    }

    @Test
    fun `active clients list Wi-Fi first by signal, then the rest, without the departed`() {
        val snapshot = RouterSnapshot(
            clients = listOf(
                RouterClient(name = "cable", link = RouterClientLink.ETHERNET),
                RouterClient(name = "far", link = RouterClientLink.WIFI, rssiDbm = -80),
                RouterClient(name = "gone", link = RouterClientLink.WIFI, rssiDbm = -40, isActive = false),
                RouterClient(name = "no signal", link = RouterClientLink.WIFI),
                RouterClient(name = "near", link = RouterClientLink.WIFI, rssiDbm = -45),
                RouterClient(name = "unknown", link = RouterClientLink.UNKNOWN),
            ),
        )

        assertEquals(listOf("near", "far", "no signal", "cable", "unknown"), snapshot.activeClients.map { it.name })
    }

    @Test
    fun `an empty snapshot has nothing to say`() {
        val snapshot = RouterSnapshot()

        assertEquals(RouterInfo(), snapshot.info)
        assertEquals(emptyList(), snapshot.activeClients)
        assertEquals(0L, snapshot.fetchedAtMillis)
    }
}
