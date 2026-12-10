package org.neteinstein.wifidoctor.feature.networks.detail

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.runningFold
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.neteinstein.wifidoctor.core.domain.usecase.AssessSignalUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.NetworkWithNeighbours
import org.neteinstein.wifidoctor.core.domain.usecase.ObserveConnectedNetworkUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.ObserveNetworkUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.ObserveOptimizationReportUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.SetNetworkOwnedUseCase
import org.neteinstein.wifidoctor.core.model.ConnectedNetwork
import org.neteinstein.wifidoctor.core.model.OptimizationReport
import org.neteinstein.wifidoctor.core.model.OptimizationTip
import org.neteinstein.wifidoctor.core.model.SignalAssessment
import org.neteinstein.wifidoctor.core.model.networkKey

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
        /** How good its signal is here: readiness for calls and browsing, estimated SNR and, when connected, advice. */
        val assessment: SignalAssessment? = null,
        /** The phone is connected to this access point. */
        val isConnected: Boolean = false,
    ) : NetworkDetailUiState
}

class NetworkDetailViewModel(
    bssid: String,
    observeNetwork: ObserveNetworkUseCase,
    observeOptimizationReport: ObserveOptimizationReportUseCase,
    observeConnectedNetwork: ObserveConnectedNetworkUseCase,
    private val assessSignal: AssessSignalUseCase,
    private val setNetworkOwned: SetNetworkOwnedUseCase,
) : ViewModel() {
    val uiState: StateFlow<NetworkDetailUiState> = combine(
        observeNetwork(bssid),
        observeOptimizationReport(),
        observeConnectedNetwork(),
    ) { details, report, connected ->
        details?.let { Observed(it, report, connected?.takeIf { c -> c.bssid.equals(it.network.bssid, ignoreCase = true) }) }
    }
        .runningFold<Observed?, NetworkDetailUiState>(NetworkDetailUiState.Loading) { previous, current ->
            when {
                current != null -> {
                    val (details, report, connected) = current
                    val network = details.network
                    NetworkDetailUiState.Content(
                        details = details,
                        isOwned = network.bssid in report.ownedBssids,
                        tips = report.tipsFor(network.bssid),
                        ownedBssids = report.ownedBssids,
                        // Connected, the connection's own reading is fresher than the last scan's.
                        assessment = assessSignal(
                            rssiDbm = connected?.rssiDbm ?: network.rssiDbm,
                            network = network,
                            networks = (details.bandNetworks + details.sameNameNetworks).distinctBy { it.bssid },
                            connected = connected,
                        ),
                        isConnected = connected != null,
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

    private data class Observed(val details: NetworkWithNeighbours, val report: OptimizationReport, val connected: ConnectedNetwork?)

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
