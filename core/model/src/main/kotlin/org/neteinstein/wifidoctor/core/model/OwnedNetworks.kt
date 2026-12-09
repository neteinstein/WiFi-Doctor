package org.neteinstein.wifidoctor.core.model

/**
 * How a network is identified when the user marks it as theirs: by SSID, so every band and mesh node of
 * the network is covered at once, or by BSSID for a hidden network, which has no name to match.
 */
sealed interface NetworkKey {
    data class Ssid(val ssid: String) : NetworkKey

    data class HiddenBssid(val bssid: String) : NetworkKey
}

val WifiNetwork.networkKey: NetworkKey
    get() = if (isHidden) NetworkKey.HiddenBssid(bssid.lowercase()) else NetworkKey.Ssid(ssid)

/**
 * The networks the user controls: they can change their channel, width or security. Every other network
 * is a neighbour whose settings are fixed, so it only ever counts as interference.
 */
data class OwnedNetworks(val keys: Set<NetworkKey> = emptySet()) {
    val isEmpty: Boolean get() = keys.isEmpty()

    fun isOwned(network: WifiNetwork): Boolean = network.networkKey in keys
}

/** Every access point sharing one [NetworkKey]: the bands and mesh nodes of one network. */
data class NetworkGroup(val key: NetworkKey, val radios: List<WifiNetwork>) {
    /** The SSID, or blank for a hidden network. */
    val name: String get() = (key as? NetworkKey.Ssid)?.ssid.orEmpty()

    val isHidden: Boolean get() = key is NetworkKey.HiddenBssid

    val isInRange: Boolean get() = radios.isNotEmpty()

    val strongestRssiDbm: Int? get() = radios.maxOfOrNull { it.rssiDbm }

    val bands: List<WifiBand> get() = radios.map { it.band }.distinct().sorted()
}

/** Groups access points by network, strongest network first; radios within a group by band, then signal. */
fun List<WifiNetwork>.groupByNetwork(): List<NetworkGroup> = groupBy { it.networkKey }
    .map { (key, radios) -> NetworkGroup(key, radios.sortedWith(compareBy<WifiNetwork> { it.band }.thenByDescending { it.rssiDbm })) }
    .sortedByDescending { it.strongestRssiDbm }

/**
 * The network among [networks] the device is connected to. Android may redact the SSID of the connection,
 * so the BSSID is matched first.
 */
fun ConnectedNetwork.networkKeyIn(networks: List<WifiNetwork>): NetworkKey? =
    networks.firstOrNull { bssid != null && it.bssid.equals(bssid, ignoreCase = true) }?.networkKey
        ?: ssid?.takeIf { it.isNotBlank() }?.let { name -> networks.firstOrNull { it.ssid == name }?.networkKey }
