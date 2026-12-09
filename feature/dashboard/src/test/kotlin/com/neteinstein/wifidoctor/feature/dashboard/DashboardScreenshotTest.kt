package com.neteinstein.wifidoctor.feature.dashboard

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.remember
import com.neteinstein.wifidoctor.core.domain.usecase.CalculateBandOccupancyUseCase
import com.neteinstein.wifidoctor.core.domain.usecase.GetChannelAdviceUseCase
import com.neteinstein.wifidoctor.core.model.WifiBand
import com.neteinstein.wifidoctor.core.screenshottesting.SCREENSHOT_NOW_MILLIS
import com.neteinstein.wifidoctor.core.screenshottesting.SampleNetworks
import com.neteinstein.wifidoctor.core.screenshottesting.ScreenshotTest
import com.neteinstein.wifidoctor.core.screenshottesting.TABLET
import org.junit.Test
import org.robolectric.annotation.Config

class DashboardScreenshotTest : ScreenshotTest() {
    private val calculate = CalculateBandOccupancyUseCase()

    private fun state(selectedBand: WifiBand, isWifiEnabled: Boolean = true): DashboardUiState {
        val networks = SampleNetworks.all
        val bands = WifiBand.entries.map { BandSummary(calculate(it, networks), isSupported = true) }
        return DashboardUiState(
            isLoading = false,
            isWifiEnabled = isWifiEnabled,
            lastUpdatedMillis = SCREENSHOT_NOW_MILLIS - 42_000,
            totalNetworks = networks.size,
            selectedBand = selectedBand,
            bands = bands,
            selectedOccupancy = bands.first { it.band == selectedBand }.occupancy,
            connectedNetwork = SampleNetworks.connected,
            channelAdvice = GetChannelAdviceUseCase(calculate)(SampleNetworks.connected, networks),
        )
    }

    @Test
    fun dashboard() = snapshotLightAndDark("dashboard") {
        DashboardScreen(
            state = state(WifiBand.GHZ_2_4),
            snackbarHostState = remember { SnackbarHostState() },
            onRefresh = {},
            onSelectBand = {},
            onOpenNetworks = {},
            onTurnOnWifi = {},
        )
    }

    @Test
    @Config(qualifiers = TABLET)
    fun dashboardTablet() = snapshotLightAndDark("dashboard_tablet") {
        DashboardScreen(
            state = state(WifiBand.GHZ_5),
            snackbarHostState = remember { SnackbarHostState() },
            onRefresh = {},
            onSelectBand = {},
            onOpenNetworks = {},
            onTurnOnWifi = {},
        )
    }

    @Test
    fun dashboardWifiOff() = snapshotLightAndDark("dashboard_wifi_off") {
        DashboardScreen(
            state = state(WifiBand.GHZ_6, isWifiEnabled = false),
            snackbarHostState = remember { SnackbarHostState() },
            onRefresh = {},
            onSelectBand = {},
            onOpenNetworks = {},
            onTurnOnWifi = {},
        )
    }

    @Test
    fun dashboardLoading() = snapshotLightAndDark("dashboard_loading") {
        DashboardScreen(
            state = DashboardUiState(),
            snackbarHostState = remember { SnackbarHostState() },
            onRefresh = {},
            onSelectBand = {},
            onOpenNetworks = {},
            onTurnOnWifi = {},
        )
    }
}
