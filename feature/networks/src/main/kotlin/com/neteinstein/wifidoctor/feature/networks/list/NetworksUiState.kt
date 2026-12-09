package com.neteinstein.wifidoctor.feature.networks.list

import androidx.compose.runtime.Immutable
import com.neteinstein.wifidoctor.core.domain.usecase.NetworkFilter
import com.neteinstein.wifidoctor.core.model.WifiBand
import com.neteinstein.wifidoctor.core.model.WifiNetwork

@Immutable
data class NetworksUiState(
    val isLoading: Boolean = true,
    val isScanning: Boolean = false,
    val filter: NetworkFilter = NetworkFilter(),
    val networks: List<WifiNetwork> = emptyList(),
    val totalCount: Int = 0,
    val countsByBand: Map<WifiBand, Int> = emptyMap(),
    val lastUpdatedMillis: Long? = null,
    val ownedBssids: Set<String> = emptySet(),
    /** Whether the user marked any network as theirs, which enables the "Mine" filter. */
    val hasOwnedNetworks: Boolean = false,
)
