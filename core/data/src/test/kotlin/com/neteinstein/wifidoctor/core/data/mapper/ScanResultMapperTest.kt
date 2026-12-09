package com.neteinstein.wifidoctor.core.data.mapper

import com.neteinstein.wifidoctor.core.data.source.RawScanResult
import com.neteinstein.wifidoctor.core.model.ChannelWidth
import com.neteinstein.wifidoctor.core.model.FrequencyRange
import com.neteinstein.wifidoctor.core.model.WifiBand
import com.neteinstein.wifidoctor.core.model.WifiSecurity
import com.neteinstein.wifidoctor.core.model.WifiStandard
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import org.junit.Test

class ScanResultMapperTest {
    private val mapper = ScanResultMapper()

    private fun raw(
        frequency: Int = 2437,
        center0: Int = 0,
        center1: Int = 0,
        width: Int = WifiConstants.CHANNEL_WIDTH_20MHZ,
        bssid: String? = "AA:BB:CC:DD:EE:FF",
        ssid: String? = "\"Home\"",
    ) = RawScanResult(
        bssid = bssid,
        ssid = ssid,
        capabilities = "[RSN-SAE-CCMP][ESS]",
        frequencyMhz = frequency,
        centerFrequency0Mhz = center0,
        centerFrequency1Mhz = center1,
        channelWidth = width,
        levelDbm = -61,
        wifiStandard = WifiConstants.WIFI_STANDARD_11AX,
        ageMillis = 1_500,
    )

    @Test
    fun `maps a 20 MHz 2_4 GHz access point`() {
        val network = assertNotNull(mapper.map(raw(), nowMillis = 10_000))

        assertEquals("aa:bb:cc:dd:ee:ff", network.bssid)
        assertEquals("Home", network.ssid)
        assertEquals(WifiBand.GHZ_2_4, network.band)
        assertEquals(6, network.channel)
        assertEquals(ChannelWidth.MHZ_20, network.channelWidth)
        assertEquals(listOf(FrequencyRange(2427, 2447)), network.occupiedRanges)
        assertEquals(-61, network.rssiDbm)
        assertEquals(WifiSecurity.WPA3, network.security)
        assertEquals(WifiStandard.WIFI_6, network.standard)
        assertEquals(8_500, network.lastSeenMillis)
        assertEquals(false, network.supportsRtt)
    }

    @Test
    fun `keeps whether the access point can measure distances`() {
        assertEquals(true, mapper.map(raw().copy(supportsRtt = true), nowMillis = 0)?.supportsRtt)
    }

    @Test
    fun `wide channels are centred on centerFreq0`() {
        val network = mapper.map(raw(frequency = 5180, center0 = 5210, width = WifiConstants.CHANNEL_WIDTH_80MHZ), 0)!!

        assertEquals(36, network.channel)
        assertEquals(listOf(FrequencyRange(5170, 5250)), network.occupiedRanges)
    }

    @Test
    fun `40 MHz 2_4 GHz channel extends above the primary channel`() {
        val network = mapper.map(raw(frequency = 2412, center0 = 2422, width = WifiConstants.CHANNEL_WIDTH_40MHZ), 0)!!

        assertEquals(listOf(FrequencyRange(2402, 2442)), network.occupiedRanges)
    }

    @Test
    fun `falls back to the primary frequency when centerFreq0 is missing or bogus`() {
        val missing = mapper.map(raw(frequency = 5180, center0 = 0, width = WifiConstants.CHANNEL_WIDTH_160MHZ), 0)!!
        val bogus = mapper.map(raw(frequency = 5180, center0 = 5700, width = WifiConstants.CHANNEL_WIDTH_80MHZ), 0)!!

        assertEquals(listOf(FrequencyRange(5100, 5260)), missing.occupiedRanges)
        assertEquals(listOf(FrequencyRange(5140, 5220)), bogus.occupiedRanges)
    }

    @Test
    fun `80 plus 80 MHz produces two segments`() {
        val network = mapper.map(
            raw(frequency = 5180, center0 = 5210, center1 = 5530, width = WifiConstants.CHANNEL_WIDTH_80MHZ_PLUS_MHZ),
            0,
        )!!

        assertEquals(ChannelWidth.MHZ_80_PLUS_80, network.channelWidth)
        assertEquals(listOf(FrequencyRange(5170, 5250), FrequencyRange(5490, 5570)), network.occupiedRanges)
    }

    @Test
    fun `80 plus 80 MHz without a second centre keeps one segment`() {
        val network = mapper.map(raw(frequency = 5180, center0 = 5210, width = WifiConstants.CHANNEL_WIDTH_80MHZ_PLUS_MHZ), 0)!!

        assertEquals(1, network.occupiedRanges.size)
    }

    @Test
    fun `320 MHz 6 GHz channel`() {
        val network = mapper.map(raw(frequency = 6115, center0 = 6105, width = WifiConstants.CHANNEL_WIDTH_320MHZ), 0)!!

        assertEquals(WifiBand.GHZ_6, network.band)
        assertEquals(33, network.channel)
        assertEquals(listOf(FrequencyRange(5945, 6265)), network.occupiedRanges)
    }

    @Test
    fun `drops results without bssid or with unknown frequencies`() {
        assertNull(mapper.map(raw(bssid = null), 0))
        assertNull(mapper.map(raw(bssid = " "), 0))
        assertNull(mapper.map(raw(frequency = 60_480), 0))
        assertNull(mapper.map(raw(frequency = 2500), 0))
    }

    @Test
    fun `hidden networks have an empty ssid`() {
        assertEquals("", mapper.map(raw(ssid = null), 0)!!.ssid)
        assertEquals("", mapper.map(raw(ssid = "<unknown ssid>"), 0)!!.ssid)
    }
}
