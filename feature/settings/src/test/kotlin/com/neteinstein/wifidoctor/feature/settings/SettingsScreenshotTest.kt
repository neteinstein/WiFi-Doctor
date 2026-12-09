package com.neteinstein.wifidoctor.feature.settings

import com.neteinstein.wifidoctor.core.model.UserPreferences
import com.neteinstein.wifidoctor.core.screenshottesting.ScreenshotTest
import org.junit.Test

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
