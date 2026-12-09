package org.neteinstein.wifidoctor.feature.signal

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.launch
import org.neteinstein.wifidoctor.core.domain.usecase.ObserveSignalMeterUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.RequestScanUseCase
import org.neteinstein.wifidoctor.core.model.SignalMeter

@Immutable
sealed interface SignalMeterUiState {
    data object Loading : SignalMeterUiState

    data object NotConnected : SignalMeterUiState

    data class Measuring(val meter: SignalMeter) : SignalMeterUiState
}

class SignalMeterViewModel(observeSignalMeter: ObserveSignalMeterUseCase, private val requestScan: RequestScanUseCase) : ViewModel() {
    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<SignalMeterUiState> = observeSignalMeter()
        .transformLatest { meter ->
            if (meter != null) {
                emit(SignalMeterUiState.Measuring(meter))
            } else {
                // Android reports the connection a moment after the screen asks: don't flash "not connected".
                delay(NOT_CONNECTED_GRACE_MILLIS)
                emit(SignalMeterUiState.NotConnected)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), SignalMeterUiState.Loading)

    /** One scan when the meter shows, for the channel width and neighbours behind the SNR and tips. */
    fun onStart() {
        viewModelScope.launch { requestScan() }
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
        const val NOT_CONNECTED_GRACE_MILLIS = 1_500L
    }
}
