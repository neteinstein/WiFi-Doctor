package org.neteinstein.wifidoctor.core.domain.usecase

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import org.neteinstein.wifidoctor.core.domain.repository.WifiScanRepository
import org.neteinstein.wifidoctor.core.model.WifiNetwork

/**
 * A single access point together with the networks that share spectrum with it.
 *
 * @property sameNameNetworks other access points broadcasting the same name, on any band (the router's
 *   other bands, mesh nodes, extenders); empty for a hidden network.
 */
data class NetworkWithNeighbours(
    val network: WifiNetwork,
    val bandNetworks: List<WifiNetwork>,
    val overlappingNetworks: List<WifiNetwork>,
    val sameNameNetworks: List<WifiNetwork> = emptyList(),
)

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
                sameNameNetworks = state.networks
                    .filter { other -> network.ssid.isNotEmpty() && other.ssid == network.ssid && other.bssid != network.bssid }
                    .sortedByDescending { it.rssiDbm },
            )
        }
        .distinctUntilChanged()
}
