package com.neteinstein.wifidoctor.core.data.mapper

import com.neteinstein.wifidoctor.core.data.source.RawConnectionInfo
import com.neteinstein.wifidoctor.core.model.ChannelWidth
import com.neteinstein.wifidoctor.core.model.WifiBand
import com.neteinstein.wifidoctor.core.model.WifiSecurity
import com.neteinstein.wifidoctor.core.model.WifiStandard
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.Test

class ParsersTest {
    @Test
    fun `security parser picks the strongest advertised protocol`() {
        assertEquals(WifiSecurity.OPEN, SecurityParser.parse("[ESS]"))
        assertEquals(WifiSecurity.OPEN, SecurityParser.parse(null))
        assertEquals(WifiSecurity.WEP, SecurityParser.parse("[WEP][ESS]"))
        assertEquals(WifiSecurity.WPA, SecurityParser.parse("[WPA-PSK-TKIP][ESS]"))
        assertEquals(WifiSecurity.WPA2, SecurityParser.parse("[WPA2-PSK-CCMP][RSN-PSK-CCMP][ESS][WPS]"))
        assertEquals(WifiSecurity.WPA3, SecurityParser.parse("[RSN-PSK+SAE-CCMP][ESS]"))
        assertEquals(WifiSecurity.OWE, SecurityParser.parse("[RSN-OWE-CCMP][ESS]"))
        assertEquals(WifiSecurity.ENTERPRISE, SecurityParser.parse("[WPA2-EAP/SHA1-CCMP][RSN-EAP/SHA1-CCMP][ESS]"))
    }

    @Test
    fun `ssid decoder strips quotes and normalises unknown ssids`() {
        assertEquals("Home", SsidDecoder.decode("\"Home\""))
        assertEquals("Home", SsidDecoder.decode("Home"))
        assertEquals("", SsidDecoder.decode("<unknown ssid>"))
        assertEquals("", SsidDecoder.decode(null))
        assertEquals("\"", SsidDecoder.decode("\""))
    }

    @Test
    fun `wifi constants map to domain enums`() {
        assertEquals(ChannelWidth.MHZ_20, WifiConstants.channelWidth(WifiConstants.CHANNEL_WIDTH_20MHZ))
        assertEquals(ChannelWidth.MHZ_40, WifiConstants.channelWidth(WifiConstants.CHANNEL_WIDTH_40MHZ))
        assertEquals(ChannelWidth.MHZ_80, WifiConstants.channelWidth(WifiConstants.CHANNEL_WIDTH_80MHZ))
        assertEquals(ChannelWidth.MHZ_160, WifiConstants.channelWidth(WifiConstants.CHANNEL_WIDTH_160MHZ))
        assertEquals(ChannelWidth.MHZ_80_PLUS_80, WifiConstants.channelWidth(WifiConstants.CHANNEL_WIDTH_80MHZ_PLUS_MHZ))
        assertEquals(ChannelWidth.MHZ_320, WifiConstants.channelWidth(WifiConstants.CHANNEL_WIDTH_320MHZ))
        assertEquals(ChannelWidth.MHZ_20, WifiConstants.channelWidth(42))

        assertEquals(WifiStandard.LEGACY, WifiConstants.wifiStandard(WifiConstants.WIFI_STANDARD_LEGACY))
        assertEquals(WifiStandard.WIFI_4, WifiConstants.wifiStandard(WifiConstants.WIFI_STANDARD_11N))
        assertEquals(WifiStandard.WIFI_5, WifiConstants.wifiStandard(WifiConstants.WIFI_STANDARD_11AC))
        assertEquals(WifiStandard.WIFI_6, WifiConstants.wifiStandard(WifiConstants.WIFI_STANDARD_11AX))
        assertEquals(WifiStandard.WIFI_7, WifiConstants.wifiStandard(WifiConstants.WIFI_STANDARD_11BE))
        assertEquals(WifiStandard.UNKNOWN, WifiConstants.wifiStandard(WifiConstants.WIFI_STANDARD_11AD))
        assertEquals(WifiStandard.UNKNOWN, WifiConstants.wifiStandard(WifiConstants.WIFI_STANDARD_UNKNOWN))
    }

    @Test
    fun `connection mapper resolves band and redacts unknown values`() {
        val mapper = ConnectionInfoMapper()

        val connected = mapper.map(RawConnectionInfo("\"Home\"", "AA:BB:CC:DD:EE:FF", 5180, -52, 866, WifiConstants.WIFI_STANDARD_11AX))
        assertEquals("Home", connected.ssid)
        assertEquals("aa:bb:cc:dd:ee:ff", connected.bssid)
        assertEquals(WifiBand.GHZ_5, connected.band)
        assertEquals(36, connected.channel)
        assertEquals(866, connected.linkSpeedMbps)
        assertEquals(WifiStandard.WIFI_6, connected.standard)
        assertNull(connected.gatewayAddress)

        val withRouter = RawConnectionInfo("\"Home\"", null, 5180, -52, 866, 0, gatewayAddress = " 192.168.1.1 ")
        assertEquals("192.168.1.1", mapper.map(withRouter).gatewayAddress)
        assertNull(mapper.map(withRouter.copy(gatewayAddress = " ")).gatewayAddress)

        val redacted = mapper.map(RawConnectionInfo("<unknown ssid>", "02:00:00:00:00:00", 2437, -70, -1, 0))
        assertNull(redacted.ssid)
        assertNull(redacted.bssid)
        assertNull(redacted.linkSpeedMbps)
        assertEquals(6, redacted.channel)
    }
}
