package org.neteinstein.wifidoctor.core.data.router.huawei

import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.Test
import org.neteinstein.wifidoctor.core.model.RouterAccessType
import org.neteinstein.wifidoctor.core.model.RouterClient
import org.neteinstein.wifidoctor.core.model.RouterClientLink
import org.neteinstein.wifidoctor.core.model.RouterInfo
import org.neteinstein.wifidoctor.core.model.RouterLine
import org.neteinstein.wifidoctor.core.model.RouterRadio
import org.neteinstein.wifidoctor.core.model.WifiBand

class HuaweiMapperTest {
    @Test
    fun `radios group interfaces by band and read their settings`() {
        val bandOf = mutableMapOf<Int, WifiBand>()

        val radios = HuaweiMapper.radios(HuaweiFixtures.WLAN_BASIC, bandOf)

        assertEquals(
            listOf(
                RouterRadio(
                    band = WifiBand.GHZ_2_4,
                    isEnabled = true,
                    channel = 6,
                    isAutoChannel = true,
                    widthMhz = null,
                    isAutoWidth = true,
                    transmitPowerPercent = 100,
                    standards = listOf("b", "g", "n"),
                    ssids = listOf("Casa"),
                ),
                RouterRadio(
                    band = WifiBand.GHZ_5,
                    isEnabled = true,
                    channel = 100,
                    isAutoChannel = false,
                    widthMhz = null,
                    isAutoWidth = true,
                    transmitPowerPercent = 60,
                    standards = listOf("a", "n", "ac", "ax"),
                    ssids = listOf("Casa-5G"),
                ),
            ),
            radios,
        )
        assertEquals(mapOf(1 to WifiBand.GHZ_2_4, 2 to WifiBand.GHZ_2_4, 5 to WifiBand.GHZ_5), bandOf)
    }

    @Test
    fun `channel width codes 1 and 2 are fixed, 0, 3 and 4 automatic, others unknown`() {
        fun width(code: String) = HuaweiMapper.radios(wlan(wifi(1, channel = "6", width = code)), mutableMapOf()).single()

        assertEquals(20 to false, width("1").let { it.widthMhz to it.isAutoWidth })
        assertEquals(40 to false, width("2").let { it.widthMhz to it.isAutoWidth })
        listOf("0", "3", "4").forEach { assertEquals(null to true, width(it).let { radio -> radio.widthMhz to radio.isAutoWidth }) }
        assertEquals(null to null, width("9").let { it.widthMhz to it.isAutoWidth })
    }

    @Test
    fun `transmit power outside 1 to 100 percent reads as unknown`() {
        fun power(value: String) =
            HuaweiMapper.radios(wlan(wifi(1, channel = "6", power = value)), mutableMapOf()).single().transmitPowerPercent

        assertEquals(1, power("1"))
        assertNull(power("0"))
        assertNull(power("150"))
        assertNull(power("auto"))
    }

    @Test
    fun `band comes from the radio, else the channel, else Huawei's SSID numbering`() {
        val page = """
            function stWlan(domain,LowerLayers) { }
            new stWlan("InternetGatewayDevice\x2eLANDevice\x2e1\x2eWLANConfiguration\x2e1","Device\x2eWiFi\x2eRadio\x2e2");
            new stWlan("InternetGatewayDevice\x2eLANDevice\x2e1\x2eWLANConfiguration\x2e3","Device\x2eWiFi\x2eRadio\x2e1");
        """.trimIndent() + wlan(
            wifi(1, channel = "6", ssid = "OnRadio2"),
            wifi(3, channel = "100", ssid = "OnRadio1"),
            wifi(6, channel = "0", ssid = "Auto5"),
            wifi(2, channel = "0", ssid = "Auto24"),
            wifi(9, channel = "0", ssid = "Unknown"),
        )
        val bandOf = mutableMapOf<Int, WifiBand>()

        val radios = HuaweiMapper.radios(page, bandOf)

        assertEquals(mapOf(1 to WifiBand.GHZ_5, 3 to WifiBand.GHZ_2_4, 6 to WifiBand.GHZ_5, 2 to WifiBand.GHZ_2_4), bandOf)
        assertEquals(listOf(listOf("OnRadio1", "Auto24"), listOf("OnRadio2", "Auto5")), radios.map { it.ssids })
        // Each band's first enabled interface gives its channel.
        assertEquals(listOf(100, 6), radios.map { it.channel })
    }

    @Test
    fun `a band whose interfaces are all off is reported disabled`() {
        val radio = HuaweiMapper.radios(wlan(wifi(1, channel = "11", enable = "0", ssid = "Off")), mutableMapOf()).single()

        assertEquals(false, radio.isEnabled)
        assertEquals(11, radio.channel)
        assertEquals(emptyList(), radio.ssids)
    }

    @Test
    fun `no page means no radios`() {
        assertEquals(emptyList(), HuaweiMapper.radios(null, mutableMapOf()))
        assertEquals(emptyList(), HuaweiMapper.radios("<html></html>", mutableMapOf()))
    }

    @Test
    fun `standards are the 802_11 letters of the mode`() {
        assertEquals(listOf("b", "g", "n"), HuaweiMapper.standards("11bgn"))
        assertEquals(listOf("b", "g", "n", "ax"), HuaweiMapper.standards("11b/g/n/ax"))
        assertEquals(listOf("be"), HuaweiMapper.standards("802.11be"))
        assertEquals(emptyList(), HuaweiMapper.standards(null))
    }

    @Test
    fun `clients are listed once each, the online entry winning, with link and band`() {
        val clients = HuaweiMapper.clients(HuaweiFixtures.LAN_USER_DEVICES, mapOf(2 to WifiBand.GHZ_5))

        assertEquals(
            listOf(
                RouterClient("A0:B1:C2:D3:E4:F5", "192.168.1.10", "Pixel-9", RouterClientLink.WIFI, WifiBand.GHZ_5),
                RouterClient("A0:B1:C2:D3:E4:01", "192.168.1.11", "Living room TV", RouterClientLink.WIFI, WifiBand.GHZ_5),
                RouterClient("A0:B1:C2:D3:E4:02", "192.168.1.2", "nas", RouterClientLink.ETHERNET),
                RouterClient("A0:B1:C2:D3:E4:03", "192.168.1.3", null, RouterClientLink.UNKNOWN),
            ),
            clients,
        )
    }

    @Test
    fun `an offline entry never replaces an online one`() {
        val page = wlanDevices(device("aa:00:00:00:00:01", "Online", "first"), device("aa:00:00:00:00:01", "Offline", "second"))

        val client = HuaweiMapper.clients(page, emptyMap())!!.single()

        assertEquals("first", client.name)
        assertEquals(true, client.isActive)
    }

    @Test
    fun `Vodafone's USERDeviceNew list is read with its own field order`() {
        val clients = HuaweiMapper.clients(HuaweiFixtures.VODAFONE_USER_DEVICES, emptyMap())

        assertEquals(listOf(RouterClient("A0:B1:C2:D3:E4:07", "192.168.1.40", "laptop", RouterClientLink.WIFI, WifiBand.GHZ_5)), clients)
    }

    @Test
    fun `no device list means unknown clients`() {
        assertNull(HuaweiMapper.clients(null, emptyMap()))
        assertNull(HuaweiMapper.clients("var UserDevinfo = new Array(null);", emptyMap()))
    }

    @Test
    fun `Vodafone status page gives the model from the description, firmware and uptime`() {
        assertEquals(
            RouterInfo(model = "HG8247X6-8N", manufacturer = "Huawei", firmware = "V5R020C10S230", uptimeSeconds = 278_400),
            HuaweiMapper.info(HuaweiFixtures.VODAFONE_STATUS, HuaweiMapper.VODAFONE_DEVICE_INFO_FIELDS),
        )
    }

    @Test
    fun `generic device info page gives the model name and the uptime variable`() {
        assertEquals(
            RouterInfo(model = "HG8245H", manufacturer = "Huawei", firmware = "V3R017C10S120", uptimeSeconds = 86_400),
            HuaweiMapper.info(HuaweiFixtures.DEVICE_INFO, HuaweiMapper.DEVICE_INFO_FIELDS),
        )
    }

    @Test
    fun `a description without a model code is the model, and a negative uptime is unknown`() {
        val page = """new stDeviceInfo("d","s","h","\x2d\x2d","Fibre\x20router","\x2d1")"""

        assertEquals(
            RouterInfo(model = "Fibre router", manufacturer = "Huawei", firmware = null, uptimeSeconds = null),
            HuaweiMapper.info(page, HuaweiMapper.VODAFONE_DEVICE_INFO_FIELDS),
        )
        assertNull(HuaweiMapper.info(null, HuaweiMapper.DEVICE_INFO_FIELDS))
        assertNull(HuaweiMapper.info("<html></html>", HuaweiMapper.DEVICE_INFO_FIELDS))
    }

    @Test
    fun `Vodafone optic page reads levels and the loss of signal flag`() {
        assertEquals(
            RouterLine(accessType = RouterAccessType.FIBRE, isUp = true, opticalRxDbm = -19.52, opticalTxDbm = 2.31),
            HuaweiMapper.line(HuaweiFixtures.VODAFONE_OPTIC),
        )
    }

    @Test
    fun `generic optic page reads levels by position, no light as absent`() {
        assertEquals(
            RouterLine(accessType = RouterAccessType.FIBRE, isUp = false, opticalRxDbm = null, opticalTxDbm = 1.90),
            HuaweiMapper.line(HuaweiFixtures.OPTIC),
        )
    }

    @Test
    fun `optic page without a loss of signal flag leaves the link state unknown`() {
        val page = """new stOpticInfo("d","2\x2e0","\x2d20\x2e0","3300","40","10")"""

        assertEquals(
            RouterLine(accessType = RouterAccessType.FIBRE, isUp = null, opticalRxDbm = -20.0, opticalTxDbm = 2.0),
            HuaweiMapper.line(page),
        )
        assertNull(HuaweiMapper.line(null))
        assertNull(HuaweiMapper.line("<html></html>"))
    }

    private fun wlan(vararg calls: String): String =
        "function stWlanWifi(domain,name,enable,ssid,mode,channel,power,Country,AutoChannelEnable,channelWidth) {}\n" +
            "var WlanWifiArr = new Array(" + calls.joinToString(",") + ",null);"

    private fun wifi(
        index: Int,
        channel: String,
        enable: String = "1",
        ssid: String = "Net$index",
        power: String = "100",
        width: String = "1",
    ): String = """new stWlanWifi("InternetGatewayDevice\x2eLANDevice\x2e1\x2eWLANConfiguration\x2e$index","ath$index","$enable",""" +
        """"$ssid","11n","$channel","$power","PT","1","$width")"""

    private fun wlanDevices(vararg calls: String): String = "var UserDevinfo = new Array(" + calls.joinToString(",") + ",null);"

    private fun device(mac: String, status: String, name: String): String =
        """new USERDevice("d","192\x2e168\x2e1\x2e9","$mac","SSID1","DHCP","","$status","WIFI","","$name","1","1","","","","")"""
}
