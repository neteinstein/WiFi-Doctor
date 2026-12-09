package org.neteinstein.wifidoctor.feature.settings

import org.junit.Test
import org.neteinstein.wifidoctor.core.model.UserPreferences
import org.neteinstein.wifidoctor.core.screenshottesting.ScreenshotTest

class SettingsScreenshotTest : ScreenshotTest() {
    @Test
    fun settings() = snapshotLightAndDark("settings") {
        SettingsScreen(
            state = SettingsUiState.Success(UserPreferences()),
            versionName = "1.0.0",
            onThemeModeChange = {},
            onDynamicColorChange = {},
            onAutoScanChange = {},
            onOpenWifiSettings = {},
        )
    }
}
