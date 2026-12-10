package org.neteinstein.wifidoctor.feature.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.neteinstein.wifidoctor.core.domain.usecase.CalculateBandOccupancyUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.GetChannelAdviceUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.GetOptimizationReportUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.GetSteadyScanUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.ObserveConnectedNetworkUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.ObserveLatencyUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.ObserveOwnedNetworksUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.ObservePeriodicScanUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.ObserveScanStateUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.ObserveUserPreferencesUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.RequestScanUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.SetNetworkOwnedUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.SetPingPausedUseCase
import org.neteinstein.wifidoctor.core.model.LatencySnapshot
import org.neteinstein.wifidoctor.core.model.NetworkKey
import org.neteinstein.wifidoctor.core.model.ScanRequestResult
import org.neteinstein.wifidoctor.core.model.WifiBand
import org.neteinstein.wifidoctor.core.model.networkKeyIn
import org.neteinstein.wifidoctor.core.ui.component.SpectrumLayer
import org.neteinstein.wifidoctor.core.ui.component.SpectrumOverlays

class DashboardViewModel(
    observeScanState: ObserveScanStateUseCase,
    observeConnectedNetwork: ObserveConnectedNetworkUseCase,
    private val getSteadyScan: GetSteadyScanUseCase,
    private val calculateBandOccupancy: CalculateBandOccupancyUseCase,
    private val getChannelAdvice: GetChannelAdviceUseCase,
    private val requestScan: RequestScanUseCase,
    private val observePeriodicScan: ObservePeriodicScanUseCase,
    observeOwnedNetworks: ObserveOwnedNetworksUseCase,
    private val getOptimizationReport: GetOptimizationReportUseCase,
    private val setNetworkOwned: SetNetworkOwnedUseCase,
    observeLatency: ObserveLatencyUseCase,
    observeUserPreferences: ObserveUserPreferencesUseCase,
    private val setPingPaused: SetPingPausedUseCase,
) : ViewModel() {
    /** `null` until the user picks a band; until then we follow the connected network's band. */
    private val userSelectedBand = MutableStateFlow<WifiBand?>(null)
    private val spectrumView = MutableStateFlow(SpectrumView())
    private val messageChannel = Channel<DashboardMessage>(Channel.BUFFERED)
    private var autoScanJob: Job? = null

    val messages: Flow<DashboardMessage> = messageChannel.receiveAsFlow()

    private val pingPaused: Flow<Boolean> = observeUserPreferences().map { it.pingPaused }.distinctUntilChanged()

    /** The latest measurement, left on screen while the ping is paused. */
    private var lastLatency: LatencySnapshot? = null

    /**
     * Live ping while connected to Wi-Fi, restarted when the router changes; `null` otherwise. While
     * paused nothing is sent: the last measurement stays frozen, or an empty one after a restart.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    private val latency: Flow<LatencySnapshot?> = combine(
        observeConnectedNetwork().map { connected -> connected?.let { LatencyProbe(it.gatewayAddress) } }.distinctUntilChanged(),
        pingPaused,
        ::Pair,
    ).flatMapLatest { (probe, paused) ->
        when {
            probe == null -> flowOf(null)

            paused -> flowOf(
                lastLatency?.takeIf { it.router?.host == probe.gatewayAddress }
                    ?: LatencySnapshot.empty(probe.gatewayAddress, ObserveLatencyUseCase.INTERNET_HOST),
            )

            else -> observeLatency(probe.gatewayAddress).onEach { lastLatency = it }
        }
    }

    val uiState: StateFlow<DashboardUiState> = combine(
        observeScanState(),
        observeConnectedNetwork(),
        observeOwnedNetworks(),
        userSelectedBand,
        spectrumView,
    ) { scan, connected, owned, userBand, view ->
        // Everything the dashboard concludes rests on the scans averaged where the phone is now, not on the
        // latest one alone: a single scan is noisy enough to change the advice every time it arrives.
        val steady = getSteadyScan(scan)
        val networks = steady.networks
        val bands = WifiBand.entries.map { band ->
            BandSummary(
                occupancy = calculateBandOccupancy(band, networks),
                isSupported = band in scan.supportedBands,
            )
        }
        val selectedBand = userBand
            ?: connected?.band
            ?: bands.filter { it.isSupported }.maxByOrNull { it.occupancy.networkCount }?.band
            ?: WifiBand.GHZ_2_4
        val selected = bands.first { it.band == selectedBand }
        val report = getOptimizationReport(networks, owned, scan.supportedBands)
        val connectedKey = connected?.networkKeyIn(networks)
        DashboardUiState(
            isLoading = !scan.hasResults,
            isScanning = scan.isScanning,
            isWifiEnabled = scan.isWifiEnabled,
            lastUpdatedMillis = scan.lastUpdatedMillis,
            totalNetworks = networks.size,
            selectedBand = selectedBand,
            bands = bands,
            selectedOccupancy = selected.occupancy,
            isSelectedBandSupported = selected.isSupported,
            connectedNetwork = connected,
            channelAdvice = getChannelAdvice(connected, networks),
            spectrumFilter = view.filter,
            spectrumOverlays = SpectrumOverlays(
                ownedBssids = report.ownedBssids,
                bestChannels = bands.mapNotNull { band -> band.occupancy.recommendedChannel?.let { band.band to it } }.toMap(),
                suggestedMoves = report.moves,
                visible = view.layers,
            ),
            report = report,
            scanStability = steady.stability,
            claimableConnectedKey = connectedKey?.takeUnless { it in owned.keys },
        )
    }.combine(latency) { state, latency -> state.copy(latency = latency) }
        .combine(pingPaused) { state, paused -> state.copy(isPingPaused = paused) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), DashboardUiState())

    /** Starts periodic scanning; call when the screen becomes visible. */
    fun onStart() {
        autoScanJob?.cancel()
        autoScanJob = viewModelScope.launch {
            observePeriodicScan().collect { result ->
                // Automatic scans stay quiet about throttling; only actionable problems are surfaced.
                if (result in ACTIONABLE_SCAN_FAILURES) {
                    result.toMessage()?.let { messageChannel.send(it) }
                }
            }
        }
    }

    fun onStop() {
        autoScanJob?.cancel()
        autoScanJob = null
    }

    fun refresh() {
        viewModelScope.launch {
            requestScan().toMessage()?.let { messageChannel.send(it) }
        }
    }

    /** Zooms the spectrum into [band] and makes it the band the detail cards describe. */
    fun selectBand(band: WifiBand) {
        userSelectedBand.value = band
        spectrumView.update { it.copy(filter = band) }
    }

    /** Shows every band at once on the spectrum card. */
    fun showAllBands() {
        spectrumView.update { it.copy(filter = null) }
    }

    fun toggleLayer(layer: SpectrumLayer) {
        spectrumView.update { view -> view.copy(layers = if (layer in view.layers) view.layers - layer else view.layers + layer) }
    }

    /** Stops or restarts the ping; remembered across app restarts. */
    fun setPingPaused(paused: Boolean) {
        viewModelScope.launch { setPingPaused.invoke(paused) }
    }

    /** One-tap "this is my network" for the connected network. */
    fun claimNetwork(key: NetworkKey) {
        viewModelScope.launch { setNetworkOwned(key, owned = true) }
    }

    private data class LatencyProbe(val gatewayAddress: String?)

    private fun ScanRequestResult.toMessage(): DashboardMessage? = when (this) {
        ScanRequestResult.STARTED -> null
        ScanRequestResult.THROTTLED -> DashboardMessage.SCAN_THROTTLED
        ScanRequestResult.WIFI_DISABLED -> DashboardMessage.WIFI_DISABLED
        ScanRequestResult.PERMISSION_DENIED -> DashboardMessage.PERMISSION_MISSING
        ScanRequestResult.LOCATION_DISABLED -> DashboardMessage.LOCATION_DISABLED
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L

        /** Failures of automatic scans worth telling the user about: they can fix them. */
        val ACTIONABLE_SCAN_FAILURES = setOf(
            ScanRequestResult.WIFI_DISABLED,
            ScanRequestResult.PERMISSION_DENIED,
            ScanRequestResult.LOCATION_DISABLED,
        )
    }
}
