package com.neteinstein.wifidoctor.core.domain.usecase

import com.neteinstein.wifidoctor.core.domain.repository.WifiScanRepository
import com.neteinstein.wifidoctor.core.model.WifiNetwork
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** A single access point together with the networks that share spectrum with it. */
data class NetworkWithNeighbours(val network: WifiNetwork, val bandNetworks: List<WifiNetwork>, val overlappingNetworks: List<WifiNetwork>)

/**
 * Observes one access point by BSSID. Emits `null` once it is no longer visible in scan results.
 */
class ObserveNetworkUseCase(private val repository: WifiScanRepository) {
    operator fun invoke(bssid: String): Flow<NetworkWithNeighbours?> = repository.scanState
        .map { state ->
            val network = state.networks.firstOrNull { it.bssid.equals(bssid, ignoreCase = true) } ?: return@map null
            val bandNetworks = state.networks.filter { it.band == network.band }
            NetworkWithNeighbours(
                network = network,
                bandNetworks = bandNetworks,
                overlappingNetworks = bandNetworks
                    .filter { other -> other.bssid != network.bssid && network.occupiedRanges.any(other::overlaps) }
                    .sortedByDescending { it.rssiDbm },
            )
        }
        .distinctUntilChanged()
}
