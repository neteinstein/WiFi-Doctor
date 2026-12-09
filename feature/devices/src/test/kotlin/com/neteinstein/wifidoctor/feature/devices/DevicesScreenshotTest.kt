package com.neteinstein.wifidoctor.feature.devices

import com.neteinstein.wifidoctor.core.model.DeviceScan
import com.neteinstein.wifidoctor.core.model.DeviceScanStatus
import com.neteinstein.wifidoctor.core.model.LocalSubnet
import com.neteinstein.wifidoctor.core.screenshottesting.ScreenshotTest
import org.junit.Test

class DevicesScreenshotTest : ScreenshotTest() {
    @Test
    fun done() = snapshotLightAndDark("devices") {
        DevicesScreen(state = DevicesUiState(SampleDevices.scans.last()), onBack = {})
    }

    /** Halfway through: the list grows as devices answer. */
    @Test
    fun scanning() = snapshotLightAndDark("devices_scanning") {
        DevicesScreen(state = DevicesUiState(SampleDevices.scans.first { it.probed == 120 }), onBack = {})
    }

    @Test
    fun needsAccess() = snapshotLightAndDark("devices_needs_access") {
        val subnet = LocalSubnet("192.168.1.23", 24, "192.168.1.1")
        DevicesScreen(state = DevicesUiState(DeviceScan(DeviceScanStatus.NEEDS_LOCAL_NETWORK_ACCESS, subnet)), onBack = {})
    }
}
