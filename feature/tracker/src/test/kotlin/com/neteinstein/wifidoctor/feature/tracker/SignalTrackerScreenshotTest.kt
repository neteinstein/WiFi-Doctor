package com.neteinstein.wifidoctor.feature.tracker

import com.neteinstein.wifidoctor.core.model.BluetoothStatus
import com.neteinstein.wifidoctor.core.model.BluetoothTrack
import com.neteinstein.wifidoctor.core.model.NearbyBluetoothDevice
import com.neteinstein.wifidoctor.core.model.RangeMeasurement
import com.neteinstein.wifidoctor.core.model.RangingState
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
                ranging = RangingState.NeedsPermission,
            ),
            onBack = {},
            actions = SignalTrackerActions(onOpenDeveloperOptions = {}),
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
                ranging = RangingState.Measuring(
                    RangeMeasurement(distanceMeters = 6.4, errorMeters = 0.8, timeMillis = SCREENSHOT_NOW_MILLIS),
                ),
            ),
            onBack = {},
        )
    }

    private val bluetoothDevices = listOf(
        NearbyBluetoothDevice("F4:7B:09:3A:11:C2", "Ana's Buds2 Pro", "Samsung", rssiDbm = -58, lastSeenMillis = SCREENSHOT_NOW_MILLIS),
        NearbyBluetoothDevice("5C:E9:1E:40:8D:07", "Living Room speaker", "Bose", rssiDbm = -66, lastSeenMillis = SCREENSHOT_NOW_MILLIS),
        NearbyBluetoothDevice("7A:12:C4:9F:03:5B", null, "Apple", rssiDbm = -71, lastSeenMillis = SCREENSHOT_NOW_MILLIS),
        NearbyBluetoothDevice("D0:03:DF:77:21:9A", "Forerunner 265", "Garmin", rssiDbm = -79, lastSeenMillis = SCREENSHOT_NOW_MILLIS),
        NearbyBluetoothDevice("3E:88:51:0B:6C:E4", null, null, rssiDbm = -88, lastSeenMillis = SCREENSHOT_NOW_MILLIS),
    )

    @Test
    fun bluetoothPicker() = snapshotLightAndDark("tracker_bluetooth_picker") {
        SignalTrackerScreen(
            state = SignalTrackerUiState.Picking(tab = TrackerTab.BLUETOOTH, bluetoothDevices = bluetoothDevices, isLoading = false),
            onBack = {},
        )
    }

    @Test
    fun bluetoothPermission() = snapshotLightAndDark("tracker_bluetooth_permission") {
        SignalTrackerScreen(
            state = SignalTrackerUiState.Picking(
                tab = TrackerTab.BLUETOOTH,
                bluetoothStatus = BluetoothStatus.NEEDS_PERMISSION,
                isLoading = false,
            ),
            onBack = {},
        )
    }

    /** Looking for lost earbuds: Bluetooth gives a reading every second. */
    @Test
    fun bluetoothTracking() = snapshotLightAndDark("tracker_bluetooth") {
        val device = bluetoothDevices.first()
        val walk = (0 until 40).map { second -> -84 + second * 2 / 3 + listOf(0, 3, -2, 1, -3, 2)[second % 6] }
        val samples = readings(*walk.toIntArray(), everyMillis = 1_000)
        SignalTrackerScreen(
            state = SignalTrackerUiState.TrackingBluetooth(
                track = BluetoothTrack(device.address, device, readings = samples, peakDbm = samples.maxOf { it.rssiDbm }),
            ),
            onBack = {},
        )
    }
}
