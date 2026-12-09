package com.neteinstein.wifidoctor.feature.mynetworks

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.neteinstein.wifidoctor.core.domain.usecase.GetOptimizationReportUseCase
import com.neteinstein.wifidoctor.core.domain.usecase.ObserveConnectedNetworkUseCase
import com.neteinstein.wifidoctor.core.domain.usecase.ObserveOwnedNetworksUseCase
import com.neteinstein.wifidoctor.core.domain.usecase.ObservePeriodicScanUseCase
import com.neteinstein.wifidoctor.core.domain.usecase.ObserveScanStateUseCase
import com.neteinstein.wifidoctor.core.domain.usecase.SetNetworkOwnedUseCase
import com.neteinstein.wifidoctor.core.model.NetworkKey
import com.neteinstein.wifidoctor.core.model.groupByNetwork
import com.neteinstein.wifidoctor.core.model.networkKeyIn
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MyNetworksViewModel(
    observeScanState: ObserveScanStateUseCase,
    observeConnectedNetwork: ObserveConnectedNetworkUseCase,
    observeOwnedNetworks: ObserveOwnedNetworksUseCase,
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
        val connectedKey = connected?.networkKeyIn(scan.networks)
        MyNetworksUiState(
            isLoading = !scan.hasResults,
            report = getOptimizationReport(scan.networks, owned, scan.supportedBands),
            candidates = scan.networks
                .filterNot(owned::isOwned)
                .groupByNetwork()
                .map { NetworkCandidate(it, isConnected = it.key == connectedKey) }
                .sortedByDescending { it.isConnected },
            bandNetworks = scan.networks.groupBy { it.band },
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
