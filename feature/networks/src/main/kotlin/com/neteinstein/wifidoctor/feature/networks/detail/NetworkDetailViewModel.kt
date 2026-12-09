package com.neteinstein.wifidoctor.feature.networks.detail

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.neteinstein.wifidoctor.core.domain.usecase.NetworkWithNeighbours
import com.neteinstein.wifidoctor.core.domain.usecase.ObserveNetworkUseCase
import com.neteinstein.wifidoctor.core.domain.usecase.ObserveOptimizationReportUseCase
import com.neteinstein.wifidoctor.core.domain.usecase.SetNetworkOwnedUseCase
import com.neteinstein.wifidoctor.core.model.OptimizationReport
import com.neteinstein.wifidoctor.core.model.OptimizationTip
import com.neteinstein.wifidoctor.core.model.networkKey
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.runningFold
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@Immutable
sealed interface NetworkDetailUiState {
    data object Loading : NetworkDetailUiState

    data object NotFound : NetworkDetailUiState

    /**
     * @property isOutOfRange the access point vanished from the latest scan; data is the last known.
     * @property isOwned the user marked this network as theirs, so [tips] may suggest changes to it.
     */
    data class Content(
        val details: NetworkWithNeighbours,
        val isOutOfRange: Boolean = false,
        val isOwned: Boolean = false,
        val tips: List<OptimizationTip> = emptyList(),
        /** Every access point the user owns on this band, highlighted on the chart. */
        val ownedBssids: Set<String> = emptySet(),
    ) : NetworkDetailUiState
}

class NetworkDetailViewModel(
    bssid: String,
    observeNetwork: ObserveNetworkUseCase,
    observeOptimizationReport: ObserveOptimizationReportUseCase,
    private val setNetworkOwned: SetNetworkOwnedUseCase,
) : ViewModel() {
    val uiState: StateFlow<NetworkDetailUiState> = combine(observeNetwork(bssid), observeOptimizationReport()) { details, report ->
        details?.let { it to report }
    }
        .runningFold<Pair<NetworkWithNeighbours, OptimizationReport>?, NetworkDetailUiState>(NetworkDetailUiState.Loading) {
                previous,
                current,
            ->
            when {
                current != null -> {
                    val (details, report) = current
                    NetworkDetailUiState.Content(
                        details = details,
                        isOwned = details.network.bssid in report.ownedBssids,
                        tips = report.tipsFor(details.network.bssid),
                        ownedBssids = report.ownedBssids,
                    )
                }

                previous is NetworkDetailUiState.Content -> previous.copy(isOutOfRange = true)

                else -> NetworkDetailUiState.NotFound
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), NetworkDetailUiState.Loading)

    /** Marks the network (every access point sharing its name) as the user's, or as a neighbour again. */
    fun setOwned(owned: Boolean) {
        val content = uiState.value as? NetworkDetailUiState.Content ?: return
        viewModelScope.launch { setNetworkOwned(content.details.network.networkKey, owned) }
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
