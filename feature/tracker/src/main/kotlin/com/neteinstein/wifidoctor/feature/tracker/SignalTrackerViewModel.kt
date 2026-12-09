package com.neteinstein.wifidoctor.feature.tracker

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.neteinstein.wifidoctor.core.domain.usecase.ObserveConnectedNetworkUseCase
import com.neteinstein.wifidoctor.core.domain.usecase.ObserveScanStateUseCase
import com.neteinstein.wifidoctor.core.domain.usecase.ObserveTrackerScansUseCase
import com.neteinstein.wifidoctor.core.domain.usecase.RequestScanUseCase
import com.neteinstein.wifidoctor.core.domain.usecase.TrackSignalUseCase
import com.neteinstein.wifidoctor.core.model.SignalTrack
import com.neteinstein.wifidoctor.core.model.TrackingMode
import com.neteinstein.wifidoctor.core.model.WifiNetwork
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@Immutable
sealed interface SignalTrackerUiState {
    /** Choosing the access point to look for: the connected one first, then strongest first. */
    data class Picking(val networks: List<WifiNetwork> = emptyList(), val connectedBssid: String? = null, val isLoading: Boolean = true) :
        SignalTrackerUiState

    /** Following one access point; [mode] is `null` until the tracker is on screen. */
    data class Tracking(val track: SignalTrack, val mode: TrackingMode? = null, val isWifiEnabled: Boolean = true) : SignalTrackerUiState
}

class SignalTrackerViewModel(
    initialBssid: String?,
    private val observeScanState: ObserveScanStateUseCase,
    private val observeConnectedNetwork: ObserveConnectedNetworkUseCase,
    private val trackSignal: TrackSignalUseCase,
    private val observeTrackerScans: ObserveTrackerScansUseCase,
    private val requestScan: RequestScanUseCase,
) : ViewModel() {
    private val selectedBssid = MutableStateFlow(initialBssid)
    private val mode = MutableStateFlow<TrackingMode?>(null)
    private var scanJob: Job? = null

    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<SignalTrackerUiState> = selectedBssid
        .flatMapLatest { bssid -> if (bssid == null) picking() else tracking(bssid) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), initialState(initialBssid))

    private fun picking() = combine(observeScanState(), observeConnectedNetwork()) { scan, connected ->
        val connectedBssid = connected?.bssid
        SignalTrackerUiState.Picking(
            networks = scan.networks.sortedWith(
                compareByDescending<WifiNetwork> { it.bssid.equals(connectedBssid, ignoreCase = true) }.thenByDescending { it.rssiDbm },
            ),
            connectedBssid = connectedBssid,
            isLoading = !scan.hasResults,
        )
    }

    private fun tracking(bssid: String) = combine(
        trackSignal(bssid),
        mode,
        observeScanState().map { it.isWifiEnabled }.distinctUntilChanged(),
    ) { track, mode, wifiEnabled -> SignalTrackerUiState.Tracking(track, mode, wifiEnabled) }

    /** Keeps readings coming while the screen is visible: Android throttles scans from the background. */
    fun onStart() {
        scanJob?.cancel()
        scanJob = viewModelScope.launch {
            selectedBssid.collectLatest { bssid ->
                mode.value = null
                if (bssid == null) {
                    requestScan()
                } else {
                    observeTrackerScans(bssid).collect { mode.value = it }
                }
            }
        }
    }

    fun onStop() {
        scanJob?.cancel()
        scanJob = null
    }

    fun selectAccessPoint(bssid: String) {
        selectedBssid.value = bssid
    }

    /** Back to the list, to look for another access point. */
    fun changeAccessPoint() {
        selectedBssid.value = null
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L

        fun initialState(bssid: String?): SignalTrackerUiState =
            if (bssid == null) SignalTrackerUiState.Picking() else SignalTrackerUiState.Tracking(SignalTrack(bssid))
    }
}
