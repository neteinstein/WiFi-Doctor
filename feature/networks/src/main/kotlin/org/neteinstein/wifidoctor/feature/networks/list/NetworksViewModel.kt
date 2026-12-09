package org.neteinstein.wifidoctor.feature.networks.list

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.neteinstein.wifidoctor.core.domain.usecase.FilterNetworksUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.NetworkFilter
import org.neteinstein.wifidoctor.core.domain.usecase.NetworkSortOrder
import org.neteinstein.wifidoctor.core.domain.usecase.ObserveOwnedNetworksUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.ObservePeriodicScanUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.ObserveScanStateUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.RequestScanUseCase
import org.neteinstein.wifidoctor.core.model.ScanRequestResult
import org.neteinstein.wifidoctor.core.model.WifiBand

class NetworksViewModel(
    observeScanState: ObserveScanStateUseCase,
    private val filterNetworks: FilterNetworksUseCase,
    private val requestScan: RequestScanUseCase,
    private val observePeriodicScan: ObservePeriodicScanUseCase,
    observeOwnedNetworks: ObserveOwnedNetworksUseCase,
) : ViewModel() {
    private val filter = MutableStateFlow(NetworkFilter())
    private val throttledChannel = Channel<Unit>(Channel.CONFLATED)
    private var autoScanJob: Job? = null

    /** Emits when a user-initiated scan was throttled by the OS. */
    val scanThrottled: Flow<Unit> = throttledChannel.receiveAsFlow()

    val uiState: StateFlow<NetworksUiState> = combine(observeScanState(), filter, observeOwnedNetworks()) { scan, filter, owned ->
        NetworksUiState(
            isLoading = !scan.hasResults,
            isScanning = scan.isScanning,
            filter = filter,
            networks = filterNetworks(scan.networks, filter, owned),
            totalCount = scan.networks.size,
            countsByBand = WifiBand.entries.associateWith { band -> scan.networks.count { it.band == band } },
            lastUpdatedMillis = scan.lastUpdatedMillis,
            ownedBssids = scan.networks.filter(owned::isOwned).mapTo(mutableSetOf()) { it.bssid },
            hasOwnedNetworks = !owned.isEmpty,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), NetworksUiState())

    fun onStart() {
        autoScanJob?.cancel()
        autoScanJob = viewModelScope.launch { observePeriodicScan().collect { } }
    }

    fun onStop() {
        autoScanJob?.cancel()
        autoScanJob = null
    }

    fun refresh() {
        viewModelScope.launch {
            if (requestScan() == ScanRequestResult.THROTTLED) throttledChannel.send(Unit)
        }
    }

    fun onQueryChange(query: String) = filter.update { it.copy(query = query) }

    fun onBandFilterChange(band: WifiBand?) = filter.update { it.copy(band = band) }

    fun onSortOrderChange(sortOrder: NetworkSortOrder) = filter.update { it.copy(sortOrder = sortOrder) }

    fun onOwnedOnlyChange(ownedOnly: Boolean) = filter.update { it.copy(ownedOnly = ownedOnly) }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
