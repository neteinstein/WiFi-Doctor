package org.neteinstein.wifidoctor.feature.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.junit.Test
import org.neteinstein.wifidoctor.core.domain.usecase.CalculateBandOccupancyUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.GetChannelAdviceUseCase
import org.neteinstein.wifidoctor.core.model.LatencyReport
import org.neteinstein.wifidoctor.core.model.LatencySnapshot
import org.neteinstein.wifidoctor.core.model.LatencyTarget
import org.neteinstein.wifidoctor.core.model.NetworkKey
import org.neteinstein.wifidoctor.core.model.OptimizationReport
import org.neteinstein.wifidoctor.core.model.ScanStability
import org.neteinstein.wifidoctor.core.model.WifiBand
import org.neteinstein.wifidoctor.core.screenshottesting.SCREENSHOT_NOW_MILLIS
import org.neteinstein.wifidoctor.core.screenshottesting.SampleNetworks
import org.neteinstein.wifidoctor.core.screenshottesting.ScreenshotTest
import org.neteinstein.wifidoctor.core.screenshottesting.TABLET
import org.neteinstein.wifidoctor.core.ui.component.SpectrumOverlays
import org.neteinstein.wifidoctor.feature.dashboard.component.LatencyCard
import org.neteinstein.wifidoctor.feature.dashboard.component.MyWifiCard
import org.robolectric.annotation.Config

class DashboardScreenshotTest : ScreenshotTest() {
    private val calculate = CalculateBandOccupancyUseCase()

    private fun state(
        selectedBand: WifiBand,
        isWifiEnabled: Boolean = true,
        spectrumFilter: WifiBand? = null,
        report: OptimizationReport = SampleNetworks.report(),
        latency: LatencySnapshot? = SampleNetworks.latency.takeIf { isWifiEnabled },
    ): DashboardUiState {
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
            spectrumFilter = spectrumFilter,
            spectrumOverlays = SpectrumOverlays(
                ownedBssids = report.ownedBssids,
                bestChannels = bands.mapNotNull { band -> band.occupancy.recommendedChannel?.let { band.band to it } }.toMap(),
                suggestedMoves = report.moves,
                visible = DashboardUiState.DEFAULT_LAYERS,
            ),
            report = report,
            claimableConnectedKey = NetworkKey.Ssid("Home").takeUnless { report.hasOwnedNetworks },
            latency = latency,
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

    /** The ping card's three states, stacked: live, paused, and router blocked by Android 17 until allowed. */
    @Test
    fun pingCardStates() = snapshotLightAndDark("ping_card_states") {
        Surface(color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                LatencyCard(SampleNetworks.latency, isPaused = false, onPausedChange = {}, onOpenSpeedTest = {}, onOpenBufferbloatTest = {})
                LatencyCard(SampleNetworks.latency, isPaused = true, onPausedChange = {}, onOpenSpeedTest = {}, onOpenBufferbloatTest = {})
                LatencyCard(
                    latency = SampleNetworks.latency.copy(
                        router = LatencyReport(LatencyTarget.ROUTER, "192.168.1.1"),
                        isRouterBlocked = true,
                    ),
                    isPaused = false,
                    onPausedChange = {},
                    onOpenSpeedTest = {},
                    onOpenBufferbloatTest = {},
                )
            }
        }
    }

    /** The My Wi-Fi card while its tip still rests on too few scans to be firm. */
    @Test
    fun myWifiCardMeasuring() = snapshotLightAndDark("my_wifi_card_measuring") {
        Surface(color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().padding(16.dp)) {
                MyWifiCard(
                    report = SampleNetworks.report(),
                    stability = ScanStability(scanCount = 1),
                    claimableKey = null,
                    onClaim = {},
                    onOpen = {},
                )
            }
        }
    }

    @Test
    @Config(qualifiers = TABLET)
    fun dashboardTablet() = snapshotLightAndDark("dashboard_tablet") {
        DashboardScreen(
            state = state(WifiBand.GHZ_5, spectrumFilter = WifiBand.GHZ_5),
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

    @Test
    fun dashboardNewUser() = snapshotLightAndDark("dashboard_new_user") {
        DashboardScreen(
            state = state(
                WifiBand.GHZ_2_4,
                spectrumFilter = WifiBand.GHZ_2_4,
                report = OptimizationReport.EMPTY,
                // Just opened: the first probes are still in flight.
                latency = LatencySnapshot(
                    router = LatencyReport(LatencyTarget.ROUTER, "192.168.1.1"),
                    internet = LatencyReport(LatencyTarget.INTERNET, "1.1.1.1"),
                ),
            ),
            snackbarHostState = remember { SnackbarHostState() },
            onRefresh = {},
            onSelectBand = {},
            onOpenNetworks = {},
            onTurnOnWifi = {},
        )
    }
}
