package org.neteinstein.wifidoctor.feature.dashboard

import org.junit.Test
import org.neteinstein.wifidoctor.core.screenshottesting.ScreenshotTest
import org.neteinstein.wifidoctor.core.ui.component.ScanAccess
import org.neteinstein.wifidoctor.core.ui.component.ScanAccessRationale

/** The screens shown instead of the dashboard (and every other scanning screen) until scans can be read. */
class PermissionGateScreenshotTest : ScreenshotTest() {
    @Test
    fun permission() = snapshotLightAndDark("gate_permission") {
        ScanAccessRationale(access = ScanAccess.NEEDS_PERMISSION, permanentlyDenied = false, onAction = {})
    }

    @Test
    fun precise() = snapshotLightAndDark("gate_precise") {
        ScanAccessRationale(access = ScanAccess.NEEDS_PRECISE, permanentlyDenied = false, onAction = {})
    }

    @Test
    fun locationOff() = snapshotLightAndDark("gate_location_off") {
        ScanAccessRationale(access = ScanAccess.LOCATION_OFF, permanentlyDenied = false, onAction = {})
    }
}
