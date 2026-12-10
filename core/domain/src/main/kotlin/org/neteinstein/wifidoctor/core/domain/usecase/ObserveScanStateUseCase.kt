package org.neteinstein.wifidoctor.core.domain.usecase

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.neteinstein.wifidoctor.core.domain.repository.WifiScanRepository
import org.neteinstein.wifidoctor.core.model.WifiNetwork
import org.neteinstein.wifidoctor.core.model.WifiScanState

/** Strongest signal first; equally strong networks by name, so the order does not depend on the scan. */
internal val STRONGEST_FIRST: Comparator<WifiNetwork> = compareByDescending<WifiNetwork> { it.rssiDbm }.thenBy { it.ssid }

/** Streams the scan state with networks ordered from strongest to weakest signal. */
class ObserveScanStateUseCase(private val repository: WifiScanRepository) {
    operator fun invoke(): Flow<WifiScanState> = repository.scanState.map { state ->
        state.copy(networks = state.networks.sortedWith(STRONGEST_FIRST))
    }
}
