package org.neteinstein.wifidoctor.core.domain.usecase

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.neteinstein.wifidoctor.core.domain.repository.WifiScanRepository
import org.neteinstein.wifidoctor.core.model.WifiNetwork
import org.neteinstein.wifidoctor.core.model.WifiScanState

/** Streams the scan state with networks ordered from strongest to weakest signal. */
class ObserveScanStateUseCase(private val repository: WifiScanRepository) {
    operator fun invoke(): Flow<WifiScanState> = repository.scanState.map { state ->
        state.copy(networks = state.networks.sortedWith(compareByDescending<WifiNetwork> { it.rssiDbm }.thenBy { it.ssid }))
    }
}
