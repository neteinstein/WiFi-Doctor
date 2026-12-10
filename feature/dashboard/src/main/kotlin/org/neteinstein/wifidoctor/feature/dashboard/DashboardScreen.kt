package org.neteinstein.wifidoctor.feature.dashboard

import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Microwave
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.koin.compose.viewmodel.koinViewModel
import org.neteinstein.wifidoctor.core.designsystem.component.AuroraBackground
import org.neteinstein.wifidoctor.core.designsystem.component.EnterAnimation
import org.neteinstein.wifidoctor.core.designsystem.component.ShimmerPlaceholder
import org.neteinstein.wifidoctor.core.model.NetworkKey
import org.neteinstein.wifidoctor.core.model.WifiBand
import org.neteinstein.wifidoctor.core.ui.component.SpectrumLayer
import org.neteinstein.wifidoctor.core.ui.component.rememberLocalNetworkAccessRequest
import org.neteinstein.wifidoctor.feature.dashboard.component.BandSelector
import org.neteinstein.wifidoctor.feature.dashboard.component.ChannelCongestionCard
import org.neteinstein.wifidoctor.feature.dashboard.component.ConnectedNetworkCard
import org.neteinstein.wifidoctor.feature.dashboard.component.LatencyCard
import org.neteinstein.wifidoctor.feature.dashboard.component.MyWifiCard
import org.neteinstein.wifidoctor.feature.dashboard.component.OccupancyCard
import org.neteinstein.wifidoctor.feature.dashboard.component.ScanHeroCard
import org.neteinstein.wifidoctor.feature.dashboard.component.SpectrumCard
import org.neteinstein.wifidoctor.feature.dashboard.component.Tool
import org.neteinstein.wifidoctor.feature.dashboard.component.ToolsCard
import org.neteinstein.wifidoctor.feature.dashboard.component.WifiDisabledBanner

private val TWO_PANE_MIN_WIDTH = 840.dp
private val CONTENT_MAX_WIDTH = 1280.dp

@Composable
fun DashboardRoute(
    onOpenNetworks: () -> Unit,
    onOpenMyNetworks: () -> Unit,
    onOpenSignalTracker: () -> Unit,
    onOpenDevices: () -> Unit,
    onOpenSignalMeter: () -> Unit,
    onOpenSiteSurvey: () -> Unit,
    onOpenInterferenceCheck: () -> Unit,
    onOpenRouter: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: DashboardViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val requestLocalNetworkAccess = rememberLocalNetworkAccessRequest()

    LifecycleStartEffect(viewModel) {
        viewModel.onStart()
        onStopOrDispose { viewModel.onStop() }
    }
    val messages = DashboardMessage.entries.associateWith { stringResource(it.textRes) }
    LaunchedEffect(viewModel) {
        viewModel.messages.collect { message -> snackbarHostState.showSnackbar(messages.getValue(message)) }
    }

    DashboardScreen(
        state = state,
        snackbarHostState = snackbarHostState,
        onRefresh = viewModel::refresh,
        onSelectBand = viewModel::selectBand,
        onOpenNetworks = onOpenNetworks,
        onTurnOnWifi = { context.startActivity(Intent(Settings.Panel.ACTION_WIFI)) },
        modifier = modifier,
        onSelectSpectrumFilter = { band -> if (band == null) viewModel.showAllBands() else viewModel.selectBand(band) },
        onToggleLayer = viewModel::toggleLayer,
        onClaimNetwork = viewModel::claimNetwork,
        onOpenMyNetworks = onOpenMyNetworks,
        onOpenSpeedTest = context::openSpeedTest,
        onOpenBufferbloatTest = { context.openUrl(BUFFERBLOAT_TEST_URL) },
        onPingPausedChange = viewModel::setPingPaused,
        onAllowLocalNetwork = requestLocalNetworkAccess,
        onOpenSignalTracker = onOpenSignalTracker,
        onOpenDevices = onOpenDevices,
        onOpenSignalMeter = onOpenSignalMeter,
        onOpenSiteSurvey = onOpenSiteSurvey,
        onOpenInterferenceCheck = onOpenInterferenceCheck,
        onOpenRouter = onOpenRouter,
    )
}

private val DashboardMessage.textRes: Int
    get() = when (this) {
        DashboardMessage.SCAN_THROTTLED -> R.string.dashboard_scan_throttled
        DashboardMessage.WIFI_DISABLED -> R.string.dashboard_wifi_disabled_message
        DashboardMessage.PERMISSION_MISSING -> R.string.dashboard_permission_missing
        DashboardMessage.LOCATION_DISABLED -> R.string.dashboard_location_disabled_message
    }

@Composable
internal fun DashboardScreen(
    state: DashboardUiState,
    snackbarHostState: SnackbarHostState,
    onRefresh: () -> Unit,
    onSelectBand: (WifiBand) -> Unit,
    onOpenNetworks: () -> Unit,
    onTurnOnWifi: () -> Unit,
    modifier: Modifier = Modifier,
    onSelectSpectrumFilter: (WifiBand?) -> Unit = {},
    onToggleLayer: (SpectrumLayer) -> Unit = {},
    onClaimNetwork: (NetworkKey) -> Unit = {},
    onOpenMyNetworks: () -> Unit = {},
    onOpenSpeedTest: () -> Unit = {},
    onOpenBufferbloatTest: () -> Unit = {},
    onPingPausedChange: (Boolean) -> Unit = {},
    onAllowLocalNetwork: () -> Unit = {},
    onOpenSignalTracker: () -> Unit = {},
    onOpenDevices: () -> Unit = {},
    onOpenSignalMeter: () -> Unit = {},
    onOpenSiteSurvey: () -> Unit = {},
    onOpenInterferenceCheck: () -> Unit = {},
    onOpenRouter: () -> Unit = {},
) {
    val actions = DashboardActions(
        onRefresh = onRefresh,
        onSelectBand = onSelectBand,
        onOpenNetworks = onOpenNetworks,
        onTurnOnWifi = onTurnOnWifi,
        onSelectSpectrumFilter = onSelectSpectrumFilter,
        onToggleLayer = onToggleLayer,
        onClaimNetwork = onClaimNetwork,
        onOpenMyNetworks = onOpenMyNetworks,
        onOpenSpeedTest = onOpenSpeedTest,
        onOpenBufferbloatTest = onOpenBufferbloatTest,
        onPingPausedChange = onPingPausedChange,
        onAllowLocalNetwork = onAllowLocalNetwork,
        onOpenSignalTracker = onOpenSignalTracker,
        onOpenDevices = onOpenDevices,
        onOpenSignalMeter = onOpenSignalMeter,
        onOpenSiteSurvey = onOpenSiteSurvey,
        onOpenInterferenceCheck = onOpenInterferenceCheck,
        onOpenRouter = onOpenRouter,
    )
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    AuroraBackground(modifier = modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
            containerColor = Color.Transparent,
            // The navigation suite already pads for the system bars it covers.
            contentWindowInsets = WindowInsets(0),
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Rounded.Radar,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(end = 8.dp).size(26.dp),
                            )
                            Text(stringResource(R.string.dashboard_title))
                        }
                    },
                    scrollBehavior = scrollBehavior,
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.92f),
                    ),
                )
            },
        ) { padding ->
            PullToRefreshBox(
                isRefreshing = state.isScanning,
                onRefresh = onRefresh,
                modifier = Modifier.padding(padding).fillMaxSize(),
            ) {
                if (state.isLoading) {
                    DashboardLoading(state, onRefresh)
                } else {
                    DashboardContent(state, actions)
                }
            }
        }
    }
}

/** Every user action of the dashboard, grouped so the content composables stay readable. */
@Immutable
private class DashboardActions(
    val onRefresh: () -> Unit,
    val onSelectBand: (WifiBand) -> Unit,
    val onOpenNetworks: () -> Unit,
    val onTurnOnWifi: () -> Unit,
    val onSelectSpectrumFilter: (WifiBand?) -> Unit,
    val onToggleLayer: (SpectrumLayer) -> Unit,
    val onClaimNetwork: (NetworkKey) -> Unit,
    val onOpenMyNetworks: () -> Unit,
    val onOpenSpeedTest: () -> Unit,
    val onOpenBufferbloatTest: () -> Unit,
    val onPingPausedChange: (Boolean) -> Unit,
    val onAllowLocalNetwork: () -> Unit,
    val onOpenSignalTracker: () -> Unit,
    val onOpenDevices: () -> Unit,
    val onOpenSignalMeter: () -> Unit,
    val onOpenSiteSurvey: () -> Unit,
    val onOpenInterferenceCheck: () -> Unit,
    val onOpenRouter: () -> Unit,
)

@Composable
private fun DashboardContent(state: DashboardUiState, actions: DashboardActions) {
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val twoPane = maxWidth >= TWO_PANE_MIN_WIDTH
        val scroll = rememberScrollState()
        val contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp)

        val overview: @Composable ColumnScope.() -> Unit = {
            AnimatedVisibility(
                visible = !state.isWifiEnabled,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                WifiDisabledBanner(onTurnOnWifi = actions.onTurnOnWifi)
            }
            EnterAnimation(index = 0) {
                ScanHeroCard(
                    totalNetworks = state.totalNetworks,
                    isScanning = state.isScanning,
                    isLoading = state.isLoading,
                    lastUpdatedMillis = state.lastUpdatedMillis,
                    onScan = actions.onRefresh,
                )
            }
            AnimatedVisibility(
                visible = state.connectedNetwork != null,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                state.connectedNetwork?.let { ConnectedNetworkCard(network = it, advice = state.channelAdvice) }
            }
            AnimatedVisibility(
                visible = state.latency != null,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                state.latency?.let {
                    LatencyCard(
                        latency = it,
                        isPaused = state.isPingPaused,
                        onPausedChange = actions.onPingPausedChange,
                        onAllowLocalNetwork = actions.onAllowLocalNetwork,
                        onOpenSpeedTest = actions.onOpenSpeedTest,
                        onOpenBufferbloatTest = actions.onOpenBufferbloatTest,
                    )
                }
            }
            EnterAnimation(index = 1) {
                MyWifiCard(
                    report = state.report,
                    stability = state.scanStability,
                    claimableKey = state.claimableConnectedKey,
                    onClaim = actions.onClaimNetwork,
                    onOpen = actions.onOpenMyNetworks,
                )
            }
            EnterAnimation(index = 1) {
                ToolsCard(
                    tools = listOf(
                        Tool(
                            Icons.Rounded.NetworkCheck,
                            stringResource(R.string.dashboard_meter_title),
                            stringResource(R.string.dashboard_meter_body),
                            actions.onOpenSignalMeter,
                        ),
                        Tool(
                            Icons.Rounded.Map,
                            stringResource(R.string.dashboard_survey_title),
                            stringResource(R.string.dashboard_survey_body),
                            actions.onOpenSiteSurvey,
                        ),
                        Tool(
                            Icons.Rounded.Microwave,
                            stringResource(R.string.dashboard_interference_title),
                            stringResource(R.string.dashboard_interference_body),
                            actions.onOpenInterferenceCheck,
                        ),
                        Tool(
                            Icons.Rounded.Devices,
                            stringResource(R.string.dashboard_devices_title),
                            stringResource(R.string.dashboard_devices_body),
                            actions.onOpenDevices,
                        ),
                        Tool(
                            Icons.Rounded.Router,
                            stringResource(R.string.dashboard_router_title),
                            stringResource(R.string.dashboard_router_body),
                            actions.onOpenRouter,
                        ),
                        Tool(
                            Icons.Rounded.MyLocation,
                            stringResource(R.string.dashboard_tracker_title),
                            stringResource(R.string.dashboard_tracker_body),
                            actions.onOpenSignalTracker,
                        ),
                    ),
                )
            }
            EnterAnimation(index = 2) {
                BandSelector(bands = state.bands, selectedBand = state.selectedBand, onSelectBand = actions.onSelectBand)
            }
        }
        val analysis: @Composable ColumnScope.() -> Unit = {
            EnterAnimation(index = 3) {
                SpectrumCard(
                    bands = state.bands,
                    filter = state.spectrumFilter,
                    overlays = state.spectrumOverlays,
                    onSelectFilter = actions.onSelectSpectrumFilter,
                    onToggleLayer = actions.onToggleLayer,
                )
            }
            EnterAnimation(index = 4) { OccupancyCard(occupancy = state.selectedOccupancy) }
            EnterAnimation(index = 5) { ChannelCongestionCard(occupancy = state.selectedOccupancy) }
        }

        Column(
            modifier = Modifier
                .widthIn(max = CONTENT_MAX_WIDTH)
                .verticalScroll(scroll)
                .padding(contentPadding),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (twoPane) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Column(Modifier.weight(0.42f), verticalArrangement = Arrangement.spacedBy(16.dp), content = overview)
                    Column(Modifier.weight(0.58f), verticalArrangement = Arrangement.spacedBy(16.dp), content = analysis)
                }
            } else {
                overview()
                analysis()
            }
            FilledTonalButton(onClick = actions.onOpenNetworks, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text(stringResource(R.string.dashboard_see_all_networks))
                Spacer(Modifier.size(8.dp))
                Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun DashboardLoading(state: DashboardUiState, onRefresh: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        ScanHeroCard(
            totalNetworks = 0,
            isScanning = true,
            isLoading = true,
            lastUpdatedMillis = state.lastUpdatedMillis,
            onScan = onRefresh,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            repeat(WifiBand.entries.size) { ShimmerPlaceholder(Modifier.weight(1f).height(150.dp)) }
        }
        ShimmerPlaceholder(Modifier.fillMaxWidth().height(320.dp))
        ShimmerPlaceholder(Modifier.fillMaxWidth().height(180.dp))
    }
}
