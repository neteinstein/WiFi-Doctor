package org.neteinstein.wifidoctor.feature.networks.log

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.neteinstein.wifidoctor.core.domain.usecase.ObserveScanLogUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.RequestScanUseCase
import org.neteinstein.wifidoctor.core.model.ScanLogEntry
import org.neteinstein.wifidoctor.core.model.ScanRequestResult

/** @property entries newest first; kept in memory while the screen is open. */
@Immutable
data class ScanLogUiState(val entries: List<ScanLogEntry> = emptyList())

sealed interface ScanLogEvent {
    /** Android refused a new scan: the next one comes when its budget allows. */
    data object Throttled : ScanLogEvent
}

class ScanLogViewModel(observeScanLog: ObserveScanLogUseCase, private val requestScan: RequestScanUseCase) : ViewModel() {
    private val events = Channel<ScanLogEvent>(Channel.BUFFERED)
    val event: Flow<ScanLogEvent> = events.receiveAsFlow()

    val uiState: StateFlow<ScanLogUiState> = observeScanLog()
        .map { ScanLogUiState(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), ScanLogUiState())

    /** Asks for a scan now; Android may refuse it (4 scans every 2 minutes). */
    fun onScan() {
        viewModelScope.launch {
            if (requestScan() == ScanRequestResult.THROTTLED) events.send(ScanLogEvent.Throttled)
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
