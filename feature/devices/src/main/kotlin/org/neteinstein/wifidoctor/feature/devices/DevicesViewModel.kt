package org.neteinstein.wifidoctor.feature.devices

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import org.neteinstein.wifidoctor.core.domain.usecase.ScanNetworkDevicesUseCase
import org.neteinstein.wifidoctor.core.model.DeviceScan
import org.neteinstein.wifidoctor.core.model.DeviceScanStatus

/** [scan] is `null` until the first answer about the network arrives. */
@Immutable
data class DevicesUiState(val scan: DeviceScan? = null) {
    val isScanning: Boolean get() = scan == null || scan.status == DeviceScanStatus.SCANNING
}

class DevicesViewModel(private val scanNetworkDevices: ScanNetworkDevicesUseCase) : ViewModel() {
    private val runs = MutableStateFlow(0)

    /** One search per run; it starts when the screen shows and ends on its own after about 20 seconds. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<DevicesUiState> = runs
        .flatMapLatest { scanNetworkDevices() }
        .map(::DevicesUiState)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), DevicesUiState())

    fun rescan() {
        runs.value++
    }

    /** Back on screen: if Wi-Fi or the permission was missing, the user may have fixed it meanwhile. */
    fun onStart() {
        val status = uiState.value.scan?.status
        if (status == DeviceScanStatus.NOT_ON_WIFI || status == DeviceScanStatus.NEEDS_LOCAL_NETWORK_ACCESS) rescan()
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
