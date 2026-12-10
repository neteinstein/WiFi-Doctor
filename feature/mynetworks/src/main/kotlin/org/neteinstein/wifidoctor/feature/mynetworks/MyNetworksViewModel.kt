package org.neteinstein.wifidoctor.feature.mynetworks

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.neteinstein.wifidoctor.core.domain.usecase.GetOptimizationReportUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.GetSteadyScanUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.ObserveConnectedNetworkUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.ObserveOwnedNetworksUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.ObservePeriodicScanUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.ObserveScanStateUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.SetNetworkOwnedUseCase
import org.neteinstein.wifidoctor.core.model.NetworkKey
import org.neteinstein.wifidoctor.core.model.groupByNetwork
import org.neteinstein.wifidoctor.core.model.networkKeyIn

class MyNetworksViewModel(
    observeScanState: ObserveScanStateUseCase,
    observeConnectedNetwork: ObserveConnectedNetworkUseCase,
    observeOwnedNetworks: ObserveOwnedNetworksUseCase,
    private val getSteadyScan: GetSteadyScanUseCase,
    private val getOptimizationReport: GetOptimizationReportUseCase,
    private val setNetworkOwned: SetNetworkOwnedUseCase,
    private val observePeriodicScan: ObservePeriodicScanUseCase,
) : ViewModel() {
    private var autoScanJob: Job? = null

    val uiState: StateFlow<MyNetworksUiState> = combine(
        observeScanState(),
        observeConnectedNetwork(),
        observeOwnedNetworks(),
    ) { scan, connected, owned ->
        // Tips rest on the scans averaged where the phone is now: one scan alone is too noisy to act on.
        val steady = getSteadyScan(scan)
        val networks = steady.networks
        val connectedKey = connected?.networkKeyIn(networks)
        MyNetworksUiState(
            isLoading = !scan.hasResults,
            report = getOptimizationReport(networks, owned, scan.supportedBands),
            stability = steady.stability,
            candidates = networks
                .filterNot(owned::isOwned)
                .groupByNetwork()
                .map { NetworkCandidate(it, isConnected = it.key == connectedKey) }
                .sortedByDescending { it.isConnected },
            bandNetworks = networks.groupBy { it.band },
            connectedKey = connectedKey,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), MyNetworksUiState())

    /** Keeps results fresh while the screen is visible. */
    fun onStart() {
        autoScanJob?.cancel()
        autoScanJob = viewModelScope.launch { observePeriodicScan().collect { } }
    }

    fun onStop() {
        autoScanJob?.cancel()
        autoScanJob = null
    }

    fun setOwned(key: NetworkKey, owned: Boolean) {
        viewModelScope.launch { setNetworkOwned(key, owned) }
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
