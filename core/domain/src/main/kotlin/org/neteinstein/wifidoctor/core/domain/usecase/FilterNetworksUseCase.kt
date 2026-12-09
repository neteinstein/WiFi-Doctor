package org.neteinstein.wifidoctor.core.domain.usecase

import org.neteinstein.wifidoctor.core.model.OwnedNetworks
import org.neteinstein.wifidoctor.core.model.WifiBand
import org.neteinstein.wifidoctor.core.model.WifiNetwork

enum class NetworkSortOrder {
    SIGNAL,
    NAME,
    CHANNEL,
}

data class NetworkFilter(
    val query: String = "",
    val band: WifiBand? = null,
    val sortOrder: NetworkSortOrder = NetworkSortOrder.SIGNAL,
    /** Only the networks the user marked as theirs. */
    val ownedOnly: Boolean = false,
)

/** Applies free-text search, band and ownership filtering and sorting to a list of networks. */
class FilterNetworksUseCase {
    operator fun invoke(networks: List<WifiNetwork>, filter: NetworkFilter, owned: OwnedNetworks = OwnedNetworks()): List<WifiNetwork> {
        val query = filter.query.trim()
        return networks
            .asSequence()
            .filter { filter.band == null || it.band == filter.band }
            .filter { !filter.ownedOnly || owned.isOwned(it) }
            .filter { query.isEmpty() || it.matches(query) }
            .sortedWith(filter.sortOrder.comparator)
            .toList()
    }

    private fun WifiNetwork.matches(query: String): Boolean = ssid.contains(query, ignoreCase = true) ||
        bssid.contains(query, ignoreCase = true) ||
        channel.toString() == query

    private val NetworkSortOrder.comparator: Comparator<WifiNetwork>
        get() = when (this) {
            NetworkSortOrder.SIGNAL -> compareByDescending<WifiNetwork> { it.rssiDbm }.thenBy { it.ssid.lowercase() }
            NetworkSortOrder.NAME -> compareBy<WifiNetwork> { it.isHidden }.thenBy { it.ssid.lowercase() }.thenByDescending { it.rssiDbm }
            NetworkSortOrder.CHANNEL -> compareBy<WifiNetwork> { it.band }.thenBy { it.channel }.thenByDescending { it.rssiDbm }
        }
}
