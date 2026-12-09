package com.neteinstein.wifidoctor.feature.networks.detail

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.neteinstein.wifidoctor.core.domain.usecase.NetworkWithNeighbours
import com.neteinstein.wifidoctor.core.domain.usecase.ObserveNetworkUseCase
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.runningFold
import kotlinx.coroutines.flow.stateIn

@Immutable
sealed interface NetworkDetailUiState {
    data object Loading : NetworkDetailUiState

    data object NotFound : NetworkDetailUiState

    /** @property isOutOfRange the access point vanished from the latest scan; data is the last known. */
    data class Content(val details: NetworkWithNeighbours, val isOutOfRange: Boolean = false) : NetworkDetailUiState
}

class NetworkDetailViewModel(bssid: String, observeNetwork: ObserveNetworkUseCase) : ViewModel() {
    val uiState: StateFlow<NetworkDetailUiState> = observeNetwork(bssid)
        .runningFold<NetworkWithNeighbours?, NetworkDetailUiState>(NetworkDetailUiState.Loading) { previous, details ->
            when {
                details != null -> NetworkDetailUiState.Content(details)
                previous is NetworkDetailUiState.Content -> previous.copy(isOutOfRange = true)
                else -> NetworkDetailUiState.NotFound
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), NetworkDetailUiState.Loading)

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
