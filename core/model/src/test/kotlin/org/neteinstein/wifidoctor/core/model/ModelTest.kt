package org.neteinstein.wifidoctor.core.model

import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test

class ModelTest {
    @Test
    fun `band is resolved from frequency`() {
        assertEquals(WifiBand.GHZ_2_4, WifiBand.fromFrequency(2437))
        assertEquals(WifiBand.GHZ_5, WifiBand.fromFrequency(5500))
        assertEquals(WifiBand.GHZ_6, WifiBand.fromFrequency(6500))
        assertNull(WifiBand.fromFrequency(5900))
        assertEquals(1200, WifiBand.GHZ_6.spectrum.widthMhz)
    }

    @Test
    fun `frequency ranges compute overlap`() {
        val a = FrequencyRange(2402, 2422)
        val b = FrequencyRange(2412, 2432)
        val c = FrequencyRange(2422, 2442)
        assertEquals(10, a.overlapMhz(b))
        assertTrue(a.overlaps(b))
        assertEquals(0, a.overlapMhz(c), "touching edges do not overlap")
        assertFalse(a.overlaps(c))
        assertEquals(20, a.widthMhz)
        assertEquals(2412, a.centerMhz)
        assertTrue(2410 in a)
        assertFalse(2430 in a)
        assertEquals(FrequencyRange(5170, 5250), FrequencyRange.centeredAt(5210, 80))
    }

    @Test
    fun `frequency range rejects inverted bounds`() {
        assertFailsWith<IllegalArgumentException> { FrequencyRange(10, 5) }
    }

    @Test
    fun `channel width reports total occupied width`() {
        assertEquals(160, ChannelWidth.MHZ_80_PLUS_80.totalWidthMhz)
        assertEquals(320, ChannelWidth.MHZ_320.totalWidthMhz)
        assertEquals(20, ChannelWidth.MHZ_20.totalWidthMhz)
    }

    @Test
    fun `signal strength buckets rssi values`() {
        assertEquals(SignalStrength.EXCELLENT, SignalStrength.fromRssi(-40))
        assertEquals(SignalStrength.GOOD, SignalStrength.fromRssi(-60))
        assertEquals(SignalStrength.FAIR, SignalStrength.fromRssi(-70))
        assertEquals(SignalStrength.WEAK, SignalStrength.fromRssi(-80))
        assertEquals(SignalStrength.UNUSABLE, SignalStrength.fromRssi(-95))
        assertEquals(0f, SignalStrength.quality(-120))
        assertEquals(1f, SignalStrength.quality(-10))
        assertEquals(0.5f, SignalStrength.quality(-60))
    }

    @Test
    fun `congestion level is derived from score`() {
        assertEquals(CongestionLevel.NONE, CongestionLevel.fromScore(0f))
        assertEquals(CongestionLevel.LOW, CongestionLevel.fromScore(0.1f))
        assertEquals(CongestionLevel.MODERATE, CongestionLevel.fromScore(0.3f))
        assertEquals(CongestionLevel.HIGH, CongestionLevel.fromScore(0.6f))
        assertEquals(CongestionLevel.SEVERE, CongestionLevel.fromScore(0.9f))
    }

    @Test
    fun `channel occupancy level is none without networks`() {
        val empty =
            ChannelOccupancy(1, FrequencyRange(0, 20), networkCount = 0, congestion = 0.9f, strongestRssiDbm = null, isRecommendable = true)
        assertEquals(CongestionLevel.NONE, empty.level)
        assertEquals(CongestionLevel.SEVERE, empty.copy(networkCount = 3).level)
    }

    @Test
    fun `wifi network exposes derived properties`() {
        val network = WifiNetwork(
            bssid = "aa",
            ssid = "",
            band = WifiBand.GHZ_5,
            frequencyMhz = 5180,
            channel = 36,
            channelWidth = ChannelWidth.MHZ_80_PLUS_80,
            occupiedRanges = listOf(FrequencyRange(5170, 5250), FrequencyRange(5490, 5570)),
            rssiDbm = -58,
            security = WifiSecurity.OPEN,
            standard = WifiStandard.WIFI_5,
            lastSeenMillis = 0,
        )
        assertTrue(network.isHidden)
        assertEquals(SignalStrength.GOOD, network.signalStrength)
        assertEquals(FrequencyRange(5170, 5570), network.occupiedSpan)
        assertTrue(network.overlaps(FrequencyRange(5500, 5520)))
        assertFalse(network.overlaps(FrequencyRange(5300, 5400)))
        assertEquals(40, network.overlapMhz(FrequencyRange(5230, 5510)))
    }

    @Test
    fun `security and standard metadata`() {
        assertFalse(WifiSecurity.OPEN.isSecure)
        assertFalse(WifiSecurity.WEP.isSecure)
        assertTrue(WifiSecurity.WPA3.isSecure)
        assertEquals(7, WifiStandard.WIFI_7.generation)
        assertNull(WifiStandard.LEGACY.generation)
    }

    @Test
    fun `scan state and band occupancy defaults`() {
        assertFalse(WifiScanState().hasResults)
        assertTrue(WifiScanState(lastUpdatedMillis = 1).hasResults)
        val empty = BandOccupancy.empty(WifiBand.GHZ_6)
        assertEquals(0, empty.networkCount)
        assertEquals(CongestionLevel.NONE, empty.congestion)
        assertEquals(ThemeMode.SYSTEM, UserPreferences().themeMode)
    }

    @Test
    fun `a scan settles after a few scans in one spot`() {
        assertFalse(ScanStability(scanCount = ScanStability.SETTLED_SCANS - 1).isSettled)
        assertTrue(ScanStability(scanCount = ScanStability.SETTLED_SCANS).isSettled)
        assertTrue(ScanStability.SETTLED.isSettled)
        assertFalse(ScanStability.SETTLED.hasMoved)
        assertTrue(ScanStability.SETTLED_SCANS <= WifiScanState.MAX_RECENT_SCANS)
    }

    @Test
    fun `connected network exposes signal strength`() {
        val connected = ConnectedNetwork("Home", null, 2437, WifiBand.GHZ_2_4, 6, -45, 300, WifiStandard.WIFI_6)
        assertEquals(SignalStrength.EXCELLENT, connected.signalStrength)
    }
}
