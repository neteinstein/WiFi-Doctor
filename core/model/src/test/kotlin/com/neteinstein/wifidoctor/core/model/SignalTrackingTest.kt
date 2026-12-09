package com.neteinstein.wifidoctor.core.model

import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.Test

class SignalTrackingTest {
    private fun track(vararg dbm: Int) = SignalTrack(
        bssid = "aa:bb:cc:dd:ee:01",
        readings = dbm.mapIndexed { index, rssi -> SignalReading(timeMillis = index * 1_000L, rssiDbm = rssi) },
    )

    @Test
    fun `the trend needs two readings and ignores a few dB of noise`() {
        assertEquals(SignalTrend.UNKNOWN, track().trend)
        assertEquals(SignalTrend.UNKNOWN, track(-60).trend)
        assertEquals(SignalTrend.STEADY, track(-60, -62).trend)
        assertEquals(SignalTrend.STEADY, track(-60, -61, -59, -58, -60).trend)
    }

    @Test
    fun `a rising signal means walking towards the access point`() {
        assertEquals(SignalTrend.CLOSER, track(-70, -66).trend)
        assertEquals(SignalTrend.CLOSER, track(-75, -74, -73, -68, -66).trend)
        assertEquals(SignalTrend.FURTHER, track(-50, -55).trend)
        assertEquals(SignalTrend.FURTHER, track(-60, -60, -61, -65, -67).trend)
    }

    @Test
    fun `only the latest readings count against the ones just before them`() {
        // Far back it was much weaker, but lately it has held steady.
        assertEquals(SignalTrend.STEADY, track(-90, -88, -60, -61, -60, -61, -60).trend)
    }

    @Test
    fun `proximity is a rough bucket, evened out for faster-fading bands`() {
        assertEquals(Proximity.RIGHT_HERE, Proximity.of(-35, WifiBand.GHZ_2_4))
        assertEquals(Proximity.CLOSE, Proximity.of(-58, null))
        assertEquals(Proximity.SAME_AREA, Proximity.of(-62, WifiBand.GHZ_2_4))
        assertEquals(Proximity.CLOSE, Proximity.of(-62, WifiBand.GHZ_5))
        assertEquals(Proximity.CLOSE, Proximity.of(-67, WifiBand.GHZ_6))
        assertEquals(Proximity.VERY_FAR, Proximity.of(-92, WifiBand.GHZ_5))
    }

    @Test
    fun `name, band and channel come from the scan or else the connection`() {
        val scanned = SignalTrack(
            bssid = "b",
            network = WifiNetwork(
                bssid = "b",
                ssid = "",
                band = WifiBand.GHZ_5,
                frequencyMhz = 5_180,
                channel = 36,
                channelWidth = ChannelWidth.MHZ_80,
                occupiedRanges = listOf(FrequencyRange.centeredAt(5_210, 80)),
                rssiDbm = -61,
                security = WifiSecurity.WPA3,
                standard = WifiStandard.WIFI_6,
                lastSeenMillis = 0,
            ),
            connected = ConnectedNetwork(
                ssid = "Office",
                bssid = "b",
                frequencyMhz = 5_180,
                band = WifiBand.GHZ_5,
                channel = 36,
                rssiDbm = -60,
                linkSpeedMbps = 400,
                standard = WifiStandard.WIFI_6,
            ),
        )
        // A hidden network's scan result has no name, but the connection knows it.
        assertEquals("Office", scanned.ssid)
        assertEquals(WifiBand.GHZ_5, scanned.band)
        assertEquals(36, scanned.channel)

        val unknown = SignalTrack(bssid = "c")
        assertNull(unknown.ssid)
        assertNull(unknown.band)
        assertNull(unknown.channel)
        assertNull(unknown.currentDbm)
        assertNull(unknown.proximity)
    }

    @Test
    fun `the current reading is the latest one`() {
        with(track(-70, -48)) {
            assertEquals(-48, currentDbm)
            assertEquals(Proximity.VERY_CLOSE, proximity)
        }
    }

    @Test
    fun `tracking modes say how often readings arrive`() {
        assertNull(TrackingMode.CONNECTED.scanIntervalMillis)
        assertEquals(3_000L, TrackingMode.FAST_SCANS.scanIntervalMillis)
        assertEquals(30_000L, TrackingMode.THROTTLED_SCANS.scanIntervalMillis)
    }
}
