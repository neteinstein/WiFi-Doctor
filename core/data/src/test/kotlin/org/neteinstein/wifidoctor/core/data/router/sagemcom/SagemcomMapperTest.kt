package org.neteinstein.wifidoctor.core.data.router.sagemcom

import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import org.junit.Test
import org.neteinstein.wifidoctor.core.model.RouterAccessType
import org.neteinstein.wifidoctor.core.model.RouterClient
import org.neteinstein.wifidoctor.core.model.RouterClientLink
import org.neteinstein.wifidoctor.core.model.RouterInfo
import org.neteinstein.wifidoctor.core.model.RouterLine
import org.neteinstein.wifidoctor.core.model.RouterRadio
import org.neteinstein.wifidoctor.core.model.RouterSnapshot
import org.neteinstein.wifidoctor.core.model.WifiBand

class SagemcomMapperTest {
    private fun json(text: String): JsonElement = Json.parseToJsonElement(text)

    private fun objects(text: String): List<JsonObject> = json(text).asArray()

    /** The values of a parsed read reply, one per xpath, as the client hands them to the mapper. */
    private fun values(reply: String): List<JsonElement?> {
        val ok = assertIs<SagemcomReply.Ok>(SagemcomProtocol.parseReply(reply))
        return SagemcomMapper.XPATHS.indices.map { ok.actions.getOrNull(it)?.value() }
    }

    @Test
    fun `maps a fibre router's TR-181 tree`() {
        val snapshot = SagemcomMapper.snapshot(values(SagemcomFixtures.READ_FIBRE))

        assertEquals(
            RouterInfo(model = "FAST5670_NOS", manufacturer = "Sagemcom", firmware = "SGNT10002020", uptimeSeconds = 356_400),
            snapshot.info,
        )
        assertEquals(RouterLine(accessType = RouterAccessType.FIBRE, isUp = true, opticalRxDbm = -19.4, opticalTxDbm = 2.3), snapshot.line)
        assertEquals(
            listOf(
                RouterRadio(
                    band = WifiBand.GHZ_2_4,
                    isEnabled = true,
                    channel = 6,
                    isAutoChannel = true,
                    widthMhz = 20,
                    isAutoWidth = true,
                    transmitPowerPercent = null,
                    standards = listOf("b", "g", "n", "ax"),
                    ssids = listOf("Casa", "Casa-Guest"),
                ),
                RouterRadio(
                    band = WifiBand.GHZ_5,
                    isEnabled = true,
                    channel = 100,
                    isAutoChannel = false,
                    widthMhz = 80,
                    isAutoWidth = false,
                    transmitPowerPercent = 60,
                    standards = listOf("a", "n", "ac", "ax"),
                    ssids = listOf("Casa-5G"),
                ),
                RouterRadio(band = WifiBand.GHZ_6, isEnabled = false, isAutoWidth = false),
            ),
            snapshot.radios,
        )
        assertEquals(
            listOf(
                RouterClient(
                    macAddress = "AA:BB:CC:00:00:01",
                    ipAddress = "192.168.1.10",
                    name = "Pixel 9",
                    link = RouterClientLink.WIFI,
                    band = WifiBand.GHZ_5,
                    rssiDbm = null,
                    downlinkRateKbps = 1_200_000,
                    uplinkRateKbps = null,
                ),
                RouterClient(
                    macAddress = "AA:BB:CC:00:00:02",
                    ipAddress = "192.168.1.11",
                    name = "tv",
                    link = RouterClientLink.WIFI,
                    band = WifiBand.GHZ_2_4,
                    rssiDbm = -52,
                    downlinkRateKbps = 72_000,
                    uplinkRateKbps = 65_000,
                ),
                RouterClient(macAddress = "AA:BB:CC:00:00:03", ipAddress = "192.168.1.2", name = "nas", link = RouterClientLink.ETHERNET),
                RouterClient(
                    macAddress = "AA:BB:CC:00:00:04",
                    ipAddress = "192.168.1.30",
                    name = "old-tablet",
                    link = RouterClientLink.WIFI,
                    band = WifiBand.GHZ_2_4,
                    isActive = false,
                ),
                RouterClient(macAddress = "AA:BB:CC:00:00:05", isActive = false),
            ),
            snapshot.clients,
        )
    }

    @Test
    fun `a router that returned nothing maps to an empty snapshot`() {
        assertEquals(RouterSnapshot(), SagemcomMapper.snapshot(values(SagemcomFixtures.READ_NOTHING)))
        assertEquals(RouterSnapshot(), SagemcomMapper.snapshot(emptyList()))
    }

    @Test
    fun `reads device info with or without its wrapper`() {
        assertEquals(
            RouterInfo(model = "FAST5657", manufacturer = "Sagemcom", firmware = "EXT1"),
            SagemcomMapper.info(json("""{"ProductClass":"FAST5657","ExternalFirmwareVersion":"EXT1","UpTime":-1}""")),
        )
        assertEquals(
            RouterInfo(model = "F@ST5684", manufacturer = "Sagemcom Broadband"),
            SagemcomMapper.info(json("""{"DeviceInfo":{"ModelName":"F@ST5684","Manufacturer":"Sagemcom Broadband"}}""")),
        )
        assertEquals(RouterInfo(), SagemcomMapper.info(null))
        assertEquals(RouterInfo(), SagemcomMapper.info(json("[]")))
    }

    @Test
    fun `reads a DSL line in TR-181 units`() {
        val line = SagemcomMapper.line(
            optical = emptyList(),
            dslLines = objects(
                """[{"Enable":true,"Status":"NotPresent"},
                    {"Enable":true,"Status":"Up","DownstreamNoiseMargin":62,"UpstreamNoiseMargin":"75",
                     "DownstreamAttenuation":185,"UpstreamAttenuation":102}]""",
            ),
            dslChannels = objects("""[{"Enable":false},{"Enable":true,"DownstreamCurrRate":51200,"UpstreamCurrRate":10240}]"""),
        )

        assertEquals(
            RouterLine(
                accessType = RouterAccessType.DSL,
                isUp = true,
                downstreamSnrMarginDb = 6.2,
                upstreamSnrMarginDb = 7.5,
                downstreamAttenuationDb = 18.5,
                upstreamAttenuationDb = 10.2,
                downstreamRateKbps = 51_200,
                upstreamRateKbps = 10_240,
            ),
            line,
        )
    }

    @Test
    fun `a line that is down keeps no stale levels`() {
        assertEquals(
            RouterLine(accessType = RouterAccessType.DSL, isUp = false),
            SagemcomMapper.line(
                emptyList(),
                objects("""[{"Status":"Down","DownstreamNoiseMargin":62}]"""),
                objects("""[{"DownstreamCurrRate":0}]"""),
            ),
        )
        assertEquals(
            RouterLine(accessType = RouterAccessType.FIBRE, isUp = false),
            SagemcomMapper.line(objects("""[{"Status":"LowerLayerDown","OpticalSignalLevel":-40000}]"""), emptyList(), emptyList()),
        )
        assertEquals(
            RouterLine(accessType = RouterAccessType.FIBRE, isUp = null, opticalRxDbm = -21.5),
            SagemcomMapper.line(objects("""[{"Status":"Unknown","OpticalSignalLevel":-21500}]"""), emptyList(), emptyList()),
        )
    }

    @Test
    fun `prefers an enabled optical interface and reports no line without one`() {
        val line = SagemcomMapper.line(
            objects("""[{"Enable":false,"Status":"Up"}]"""),
            objects("""[{"Enable":"1","Status":"Dormant"}]"""),
            emptyList(),
        )
        assertEquals(RouterLine(accessType = RouterAccessType.DSL, isUp = false), line)

        assertNull(SagemcomMapper.line(emptyList(), emptyList(), emptyList()))
        assertNull(SagemcomMapper.line(emptyList(), objects("""[{"Enable":false}]"""), emptyList()))
    }

    @Test
    fun `reads bands, widths and optical levels`() {
        assertEquals(WifiBand.GHZ_2_4, SagemcomMapper.band("2.4 GHz"))
        assertEquals(WifiBand.GHZ_5, SagemcomMapper.band("5GHz"))
        assertEquals(WifiBand.GHZ_6, SagemcomMapper.band("6ghz"))
        assertNull(SagemcomMapper.band("60GHz"))
        assertNull(SagemcomMapper.band(null))

        assertEquals(160, SagemcomMapper.megahertz(" 160MHz "))
        assertNull(SagemcomMapper.megahertz("Auto"))
        assertNull(SagemcomMapper.megahertz("20/40MHz"))
        assertNull(SagemcomMapper.megahertz("0MHz"))
        assertNull(SagemcomMapper.megahertz(null))

        assertEquals(-19.4, SagemcomMapper.dbm(-19_400))
    }

    @Test
    fun `links clients by interface type, station list or layer 1 interface`() {
        val clients = SagemcomMapper.clients(
            hosts = objects(
                """[{"PhysAddress":"a1","InterfaceType":"802.11"},
                    {"PhysAddress":"a2","InterfaceType":"Ethernet"},
                    {"PhysAddress":"a3","Layer1Interface":"Device.Ethernet.Interface.2"},
                    {"PhysAddress":"a4","Layer1Interface":"Device.WiFi.SSID.1"},
                    {"PhysAddress":"a5","InterfaceType":"USB"},
                    {"PhysAddress":"a6"}]""",
            ),
            accessPoints = objects(
                """[{"SSIDReference":"Device.WiFi.SSID.9","AssociatedDevices":[{"MACAddress":"a6","SignalStrength":-130}]}]""",
            ),
            ssids = objects("""[{"uid":1,"SSID":"Casa","LowerLayers":"Device.WiFi.Radio.1"}]"""),
            radios = objects("""[{"uid":1,"OperatingFrequencyBand":"5GHz"}]"""),
        )

        assertEquals(
            listOf(
                RouterClientLink.WIFI,
                RouterClientLink.ETHERNET,
                RouterClientLink.ETHERNET,
                RouterClientLink.WIFI,
                RouterClientLink.UNKNOWN,
                RouterClientLink.WIFI,
            ),
            clients.map { it.link },
        )
        assertEquals(listOf(null, null, null, WifiBand.GHZ_5, null, null), clients.map { it.band })
        assertEquals(listOf(false, false, false, false, false, true), clients.map { it.isActive })
        assertNull(clients.last().rssiDbm, "-130 dBm is no measurement")
    }

    @Test
    fun `an SSID belongs to the radio its first reference names, if any`() {
        val radio = SagemcomMapper.radio(
            objects("""[{"uid":1}]""").single(),
            objects(
                """[{"SSID":"Orphan","LowerLayers":"Device/WiFi/Radios/Radio"},
                    {"SSID":"Shared","LowerLayers":"Device/WiFi/Radios/Radio[@uid='1'], Device/WiFi/Radios/Radio[@uid='2']"},
                    {"SSID":"Other","LowerLayers":"Device/WiFi/Radios/Radio[@uid='2'], Device/WiFi/Radios/Radio[@uid='1']"}]""",
            ),
        )

        assertEquals(listOf("Shared"), radio.ssids)
    }
}
