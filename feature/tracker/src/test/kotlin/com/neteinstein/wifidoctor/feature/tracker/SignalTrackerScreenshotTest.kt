package com.neteinstein.wifidoctor.feature.tracker

import com.neteinstein.wifidoctor.core.model.SignalReading
import com.neteinstein.wifidoctor.core.model.SignalTrack
import com.neteinstein.wifidoctor.core.model.TrackingMode
import com.neteinstein.wifidoctor.core.screenshottesting.SCREENSHOT_NOW_MILLIS
import com.neteinstein.wifidoctor.core.screenshottesting.SampleNetworks
import com.neteinstein.wifidoctor.core.screenshottesting.ScreenshotTest
import org.junit.Test

class SignalTrackerScreenshotTest : ScreenshotTest() {
    private fun readings(vararg dbm: Int, everyMillis: Long) =
        dbm.mapIndexed { index, rssi -> SignalReading(SCREENSHOT_NOW_MILLIS - (dbm.size - index) * everyMillis, rssi) }

    @Test
    fun picker() = snapshotLightAndDark("tracker_picker") {
        val connected = SampleNetworks.connected.bssid
        SignalTrackerScreen(
            state = SignalTrackerUiState.Picking(
                networks = SampleNetworks.all.sortedWith(
                    compareByDescending<com.neteinstein.wifidoctor.core.model.WifiNetwork> { it.bssid == connected }
                        .thenByDescending { it.rssiDbm },
                ),
                connectedBssid = connected,
                isLoading = false,
            ),
            onBack = {},
        )
    }

    /** Walking towards a neighbour's access point with throttled scans: a reading every 30 seconds. */
    @Test
    fun throttledScans() = snapshotLightAndDark("tracker_scans") {
        val network = SampleNetworks.all.first { it.ssid == "Home 5G" }
        val samples = readings(-81, -79, -80, -76, -74, -75, -71, -69, -70, -66, -64, -61, -59, everyMillis = 30_000)
        SignalTrackerScreen(
            state = SignalTrackerUiState.Tracking(
                track = SignalTrack(bssid = network.bssid, network = network, readings = samples, peakDbm = samples.maxOf { it.rssiDbm }),
                mode = TrackingMode.THROTTLED_SCANS,
            ),
            onBack = {},
            onOpenDeveloperOptions = {},
        )
    }

    /** Connected to it: a reading every second; the user walked past it and is now heading away. */
    @Test
    fun connected() = snapshotLightAndDark("tracker_connected") {
        val network = SampleNetworks.all.first { it.bssid == SampleNetworks.connected.bssid }
        val walk = (0 until 90).map { second ->
            val approach = if (second < 60) -72 + second * 30 / 60 else -42 - (second - 60) * 2 / 3
            approach + listOf(0, 2, -1, 1, -2, 0, 1)[second % 7]
        }
        val samples = readings(*walk.toIntArray(), everyMillis = 1_000)
        SignalTrackerScreen(
            state = SignalTrackerUiState.Tracking(
                track = SignalTrack(
                    bssid = network.bssid,
                    network = network,
                    connected = SampleNetworks.connected,
                    readings = samples,
                    peakDbm = samples.maxOf { it.rssiDbm },
                ),
                mode = TrackingMode.CONNECTED,
            ),
            onBack = {},
        )
    }
}
