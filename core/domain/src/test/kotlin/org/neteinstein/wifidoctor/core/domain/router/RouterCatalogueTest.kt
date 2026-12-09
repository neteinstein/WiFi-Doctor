package org.neteinstein.wifidoctor.core.domain.router

import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test
import org.neteinstein.wifidoctor.core.model.InternetProvider
import org.neteinstein.wifidoctor.core.model.RouterFamily
import org.neteinstein.wifidoctor.core.model.RouterScheme

class RouterCatalogueTest {
    private val models = RouterCatalogue.models

    @Test
    fun `ids are unique, stable and named after the provider`() {
        assertEquals(models.size, models.map { it.id }.toSet().size)
        models.forEach { model ->
            assertTrue(model.id.startsWith(model.provider.name.lowercase() + "-"), model.id)
            assertTrue(model.id.matches(Regex("[a-z0-9-]+")), model.id)
        }
    }

    @Test
    fun `finds a model by id, and nothing for an unknown one`() {
        assertEquals("Smart Router Wi-Fi 6", RouterCatalogue.find("vodafone-smart-router-wifi6")?.name)
        assertNull(RouterCatalogue.find("vodafone-smart-router-99"))
        assertNull(RouterCatalogue.find(""))
    }

    @Test
    fun `every provider has a router the app can read`() {
        InternetProvider.entries.forEach { provider ->
            assertTrue(models.any { it.provider == provider && it.isSupported }, provider.name)
        }
    }

    @Test
    fun `every supported router has an address to start from`() {
        models.filter { it.isSupported }.forEach { model ->
            assertNotNull(model.defaultAddress, model.id)
            assertTrue(model.schemes.isNotEmpty(), model.id)
        }
    }

    @Test
    fun `providers keep their usual defaults`() {
        models.filter { it.provider == InternetProvider.MEO && it.isSupported }.forEach { model ->
            assertEquals(RouterFamily.ALTICE_TELNET, model.family, model.id)
            assertEquals("192.168.1.254", model.defaultAddress, model.id)
        }
        models.filter { it.family == RouterFamily.HUAWEI_ONT }.forEach { model ->
            assertEquals(InternetProvider.VODAFONE, model.provider, model.id)
            assertEquals("vodafone", model.defaultUsername, model.id)
            assertEquals(listOf(RouterScheme.HTTPS, RouterScheme.HTTP), model.schemes, model.id)
            assertEquals("192.168.1.1", model.defaultAddress, model.id)
        }
        models.filter { it.provider == InternetProvider.NOS && it.isSupported }.forEach { model ->
            assertEquals(RouterFamily.SAGEMCOM_JSON, model.family, model.id)
            assertEquals("192.168.1.1", model.defaultAddress, model.id)
        }
    }

    @Test
    fun `only models an open-source client logs in to are confirmed`() {
        val confirmed = models.filter { it.isSupported && it.isProtocolConfirmed }.map { it.id }

        assertEquals(listOf("meo-fibergateway-wifi6", "meo-fibergateway", "vodafone-smart-router-wifi6"), confirmed)
    }
}
