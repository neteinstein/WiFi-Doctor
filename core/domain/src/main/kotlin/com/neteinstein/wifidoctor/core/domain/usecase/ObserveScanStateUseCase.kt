package com.neteinstein.wifidoctor.core.domain.usecase

import com.neteinstein.wifidoctor.core.domain.repository.WifiScanRepository
import com.neteinstein.wifidoctor.core.model.WifiNetwork
import com.neteinstein.wifidoctor.core.model.WifiScanState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Streams the scan state with networks ordered from strongest to weakest signal. */
class ObserveScanStateUseCase(private val repository: WifiScanRepository) {
    operator fun invoke(): Flow<WifiScanState> = repository.scanState.map { state ->
        state.copy(networks = state.networks.sortedWith(compareByDescending<WifiNetwork> { it.rssiDbm }.thenBy { it.ssid }))
    }
}
