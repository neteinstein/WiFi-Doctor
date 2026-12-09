package com.neteinstein.wifidoctor.feature.tracker

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.neteinstein.wifidoctor.core.domain.usecase.GetBluetoothStatusUseCase
import com.neteinstein.wifidoctor.core.domain.usecase.ObserveBluetoothDevicesUseCase
import com.neteinstein.wifidoctor.core.domain.usecase.ObserveConnectedNetworkUseCase
import com.neteinstein.wifidoctor.core.domain.usecase.ObserveRangingUseCase
import com.neteinstein.wifidoctor.core.domain.usecase.ObserveScanStateUseCase
import com.neteinstein.wifidoctor.core.domain.usecase.ObserveTrackerScansUseCase
import com.neteinstein.wifidoctor.core.domain.usecase.RequestScanUseCase
import com.neteinstein.wifidoctor.core.domain.usecase.TrackBluetoothDeviceUseCase
import com.neteinstein.wifidoctor.core.domain.usecase.TrackSignalUseCase
import com.neteinstein.wifidoctor.core.model.BluetoothStatus
import com.neteinstein.wifidoctor.core.model.BluetoothTrack
import com.neteinstein.wifidoctor.core.model.NearbyBluetoothDevice
import com.neteinstein.wifidoctor.core.model.RangingState
import com.neteinstein.wifidoctor.core.model.SignalTrack
import com.neteinstein.wifidoctor.core.model.TrackingMode
import com.neteinstein.wifidoctor.core.model.WifiNetwork
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.runningReduce
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Which radio the picker lists. */
enum class TrackerTab { WIFI, BLUETOOTH }

/** What the user is looking for. */
sealed interface TrackerTarget {
    data class AccessPoint(val bssid: String) : TrackerTarget

    data class BluetoothDevice(val address: String) : TrackerTarget
}

@Immutable
sealed interface SignalTrackerUiState {
    /** Choosing what to look for: on Wi-Fi the connected access point first, then strongest first. */
    data class Picking(
        val tab: TrackerTab = TrackerTab.WIFI,
        val networks: List<WifiNetwork> = emptyList(),
        val connectedBssid: String? = null,
        val isLoading: Boolean = true,
        val bluetoothStatus: BluetoothStatus = BluetoothStatus.READY,
        val bluetoothDevices: List<NearbyBluetoothDevice> = emptyList(),
    ) : SignalTrackerUiState

    /** Following one access point; [mode] is `null` until the tracker is on screen. */
    data class Tracking(
        val track: SignalTrack,
        val mode: TrackingMode? = null,
        val isWifiEnabled: Boolean = true,
        val ranging: RangingState = RangingState.Unsupported,
    ) : SignalTrackerUiState

    /** Following one Bluetooth device. */
    data class TrackingBluetooth(val track: BluetoothTrack, val bluetoothStatus: BluetoothStatus = BluetoothStatus.READY) :
        SignalTrackerUiState
}

@Suppress("LongParameterList") // One use case per job keeps each of them small and testable.
class SignalTrackerViewModel(
    initialBssid: String?,
    private val observeScanState: ObserveScanStateUseCase,
    private val observeConnectedNetwork: ObserveConnectedNetworkUseCase,
    private val trackSignal: TrackSignalUseCase,
    private val observeTrackerScans: ObserveTrackerScansUseCase,
    private val requestScan: RequestScanUseCase,
    private val observeRanging: ObserveRangingUseCase,
    private val getBluetoothStatus: GetBluetoothStatusUseCase,
    private val observeBluetoothDevices: ObserveBluetoothDevicesUseCase,
    private val trackBluetoothDevice: TrackBluetoothDeviceUseCase,
) : ViewModel() {
    private val tab = MutableStateFlow(TrackerTab.WIFI)
    private val target = MutableStateFlow<TrackerTarget?>(initialBssid?.let(TrackerTarget::AccessPoint))
    private val mode = MutableStateFlow<TrackingMode?>(null)

    /** Bumped whenever a permission or Bluetooth may have changed: on return to the screen, or after a prompt. */
    private val checks = MutableStateFlow(0)
    private var scanJob: Job? = null

    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<SignalTrackerUiState> = target
        .flatMapLatest { target ->
            when (target) {
                null -> tab.flatMapLatest { if (it == TrackerTab.WIFI) pickingWifi() else pickingBluetooth() }
                is TrackerTarget.AccessPoint -> trackingAccessPoint(target.bssid)
                is TrackerTarget.BluetoothDevice -> trackingBluetooth(target.address)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), initialState(initialBssid))

    private fun pickingWifi() = combine(observeScanState(), observeConnectedNetwork()) { scan, connected ->
        val connectedBssid = connected?.bssid
        SignalTrackerUiState.Picking(
            tab = TrackerTab.WIFI,
            networks = scan.networks.sortedWith(
                compareByDescending<WifiNetwork> { it.bssid.equals(connectedBssid, ignoreCase = true) }.thenByDescending { it.rssiDbm },
            ),
            connectedBssid = connectedBssid,
            isLoading = !scan.hasResults,
        )
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun pickingBluetooth(): Flow<SignalTrackerUiState> = checks
        .map { getBluetoothStatus() }
        .distinctUntilChanged()
        .flatMapLatest { status ->
            val picking = SignalTrackerUiState.Picking(tab = TrackerTab.BLUETOOTH, bluetoothStatus = status)
            if (status != BluetoothStatus.READY) {
                flowOf(picking.copy(isLoading = false))
            } else {
                observeBluetoothDevices().map { picking.copy(bluetoothDevices = it, isLoading = it.isEmpty()) }
            }
        }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun trackingAccessPoint(bssid: String): Flow<SignalTrackerUiState> {
        // Once a scan said the access point can measure distances, keep trying even if it drops out of a scan.
        val supportsRtt = observeScanState()
            .map { scan -> scan.networks.any { it.bssid.equals(bssid, ignoreCase = true) && it.supportsRtt } }
            .runningReduce { supported, now -> supported || now }
            .distinctUntilChanged()
        val ranging = combine(supportsRtt, checks, ::Pair)
            .flatMapLatest { (supported, _) -> observeRanging(bssid, supported) }
            .onStart { emit(RangingState.Unsupported) }
        return combine(
            trackSignal(bssid),
            mode,
            observeScanState().map { it.isWifiEnabled }.distinctUntilChanged(),
            ranging,
        ) { track, mode, wifiEnabled, ranging -> SignalTrackerUiState.Tracking(track, mode, wifiEnabled, ranging) }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun trackingBluetooth(address: String): Flow<SignalTrackerUiState> = checks
        .map { getBluetoothStatus() }
        .distinctUntilChanged()
        .flatMapLatest { status ->
            if (status != BluetoothStatus.READY) {
                flowOf(SignalTrackerUiState.TrackingBluetooth(BluetoothTrack(address, isInRange = false), status))
            } else {
                trackBluetoothDevice(address).map { SignalTrackerUiState.TrackingBluetooth(it, status) }
            }
        }

    /** Keeps Wi-Fi readings coming while the screen is visible: Android throttles scans from the background. */
    fun onStart() {
        checks.value++
        scanJob?.cancel()
        scanJob = viewModelScope.launch {
            combine(target, tab, ::Pair).collectLatest { (target, tab) ->
                mode.value = null
                when {
                    target is TrackerTarget.AccessPoint -> observeTrackerScans(target.bssid).collect { mode.value = it }

                    target == null && tab == TrackerTab.WIFI -> requestScan()

                    // Bluetooth scans run for as long as their results are collected.
                    else -> Unit
                }
            }
        }
    }

    fun onStop() {
        scanJob?.cancel()
        scanJob = null
    }

    /** A permission prompt was answered: look again at what is allowed now. */
    fun onPermissionResult() {
        checks.value++
    }

    fun selectTab(tab: TrackerTab) {
        this.tab.value = tab
    }

    fun selectAccessPoint(bssid: String) {
        target.value = TrackerTarget.AccessPoint(bssid)
    }

    fun selectBluetoothDevice(address: String) {
        target.value = TrackerTarget.BluetoothDevice(address)
    }

    /** Back to the list, to look for something else. */
    fun changeTarget() {
        target.value = null
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L

        fun initialState(bssid: String?): SignalTrackerUiState =
            if (bssid == null) SignalTrackerUiState.Picking() else SignalTrackerUiState.Tracking(SignalTrack(bssid))
    }
}
