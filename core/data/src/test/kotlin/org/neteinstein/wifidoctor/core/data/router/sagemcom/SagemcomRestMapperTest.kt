package org.neteinstein.wifidoctor.core.data.router.sagemcom

import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import org.junit.Test
import org.neteinstein.wifidoctor.core.model.RouterClient
import org.neteinstein.wifidoctor.core.model.RouterClientLink
import org.neteinstein.wifidoctor.core.model.RouterInfo
import org.neteinstein.wifidoctor.core.model.RouterSnapshot

class SagemcomRestMapperTest {
    private fun parse(text: String) = SagemcomRestMapper.parse(text)

    @Test
    fun `reads the device`() {
        assertEquals(
            RouterInfo(model = "F@ST5670", manufacturer = "Sagemcom", firmware = "SGNT10003030", uptimeSeconds = 7_200),
            SagemcomRestMapper.info(parse(SagemcomFixtures.REST_DEVICE)),
        )
        assertEquals(
            RouterInfo(model = "F@ST5657", manufacturer = "Sagemcom"),
            SagemcomRestMapper.info(parse("""{"device":{"modelname":"F@ST5657","uptime":-3}}""")),
        )
        assertEquals(RouterInfo(manufacturer = "Sagemcom"), SagemcomRestMapper.info(parse("[]")))
        assertEquals(RouterInfo(manufacturer = "Sagemcom"), SagemcomRestMapper.info(null))
    }

    @Test
    fun `reads Wi-Fi and Ethernet clients from home`() {
        assertEquals(
            listOf(
                RouterClient(macAddress = "AA:BB:CC:00:00:01", ipAddress = "192.168.1.10", name = "Pixel 9", link = RouterClientLink.WIFI),
                RouterClient(
                    macAddress = "AA:BB:CC:00:00:03",
                    ipAddress = "192.168.1.2",
                    name = "nas",
                    link = RouterClientLink.ETHERNET,
                    isActive = false,
                ),
            ),
            SagemcomRestMapper.homeClients(parse(SagemcomFixtures.REST_HOME)),
        )
        assertEquals(
            emptyList(),
            SagemcomRestMapper.homeClients(parse("""{"wirelessListDevice":[]}""")),
            "an empty list is still a list: no need for hosts",
        )
    }

    @Test
    fun `home without client lists defers to hosts`() {
        assertNull(SagemcomRestMapper.homeClients(parse(SagemcomFixtures.REST_HOME_WITHOUT_LISTS)))
        assertNull(SagemcomRestMapper.homeClients(parse("""{"wirelessListDevice":"none"}""")))
        assertNull(SagemcomRestMapper.homeClients(parse("1")))
        assertNull(SagemcomRestMapper.homeClients(null))
    }

    @Test
    fun `reads hosts under whichever key the firmware uses`() {
        assertEquals(
            listOf(
                RouterClient(macAddress = "AA:BB:CC:00:00:01", ipAddress = "192.168.1.10", name = "Pixel 9", link = RouterClientLink.WIFI),
                RouterClient(macAddress = "AA:BB:CC:00:00:03", name = "nas", link = RouterClientLink.ETHERNET, isActive = false),
                RouterClient(name = "printer", link = RouterClientLink.ETHERNET),
                RouterClient(),
            ),
            SagemcomRestMapper.hosts(parse(SagemcomFixtures.REST_HOSTS)),
        )
        assertEquals(
            listOf("tv"),
            SagemcomRestMapper.hosts(parse("""[{"hostname":"tv","interface":"wlan0"}]""")).map { it.name },
        )
        assertEquals(
            listOf(RouterClientLink.WIFI),
            SagemcomRestMapper.hosts(parse("""{"devices":[{"connectionType":"Wireless"}]}""")).map { it.link },
        )
        assertTrue(SagemcomRestMapper.hosts(parse("""{"other":[]}""")).isEmpty())
        assertTrue(SagemcomRestMapper.hosts(parse("\"text\"")).isEmpty())
        assertTrue(SagemcomRestMapper.hosts(null).isEmpty())
    }

    @Test
    fun `an HTML page or broken JSON gives no data`() {
        // The JSON tree parser takes an unquoted top-level word for a primitive: no object, no data.
        val html = parse("<html>login</html>")
        assertTrue(html !is JsonObject && html !is JsonArray)
        assertNull(SagemcomRestMapper.homeClients(html))
        assertTrue(SagemcomRestMapper.hosts(html).isEmpty())
        assertNull(parse(""))
        assertNull(parse("""{"hosts":["""))
    }

    @Test
    fun `a snapshot holds the device and its clients, nothing more`() {
        val clients = listOf(RouterClient(name = "tv"))

        assertEquals(
            RouterSnapshot(
                info = RouterInfo(model = "F@ST5670", manufacturer = "Sagemcom", firmware = "SGNT10003030", uptimeSeconds = 7_200),
                clients = clients,
            ),
            SagemcomRestMapper.snapshot(parse(SagemcomFixtures.REST_DEVICE), clients),
        )
    }
}
