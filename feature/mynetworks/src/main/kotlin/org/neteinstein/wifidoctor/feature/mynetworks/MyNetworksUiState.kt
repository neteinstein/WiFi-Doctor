package org.neteinstein.wifidoctor.feature.mynetworks

import androidx.compose.runtime.Immutable
import org.neteinstein.wifidoctor.core.model.NetworkGroup
import org.neteinstein.wifidoctor.core.model.NetworkKey
import org.neteinstein.wifidoctor.core.model.OptimizationReport
import org.neteinstein.wifidoctor.core.model.ScanStability
import org.neteinstein.wifidoctor.core.model.WifiBand
import org.neteinstein.wifidoctor.core.model.WifiNetwork

@Immutable
data class MyNetworksUiState(
    val isLoading: Boolean = true,
    val report: OptimizationReport = OptimizationReport.EMPTY,
    /** How many scans in this spot the tips are averaged over; until it settles they may still change. */
    val stability: ScanStability = ScanStability.SETTLED,
    /** Networks in range that the user has not claimed: neighbours unless they say otherwise. */
    val candidates: List<NetworkCandidate> = emptyList(),
    /** Every network per band, for previewing suggested moves against everything else on the band. */
    val bandNetworks: Map<WifiBand, List<WifiNetwork>> = emptyMap(),
    /** Key of the network the device is connected to, the most likely one to be the user's. */
    val connectedKey: NetworkKey? = null,
) {
    val connectedCandidate: NetworkCandidate? get() = candidates.firstOrNull { it.group.key == connectedKey }
}

@Immutable
data class NetworkCandidate(val group: NetworkGroup, val isConnected: Boolean)

/** Stable list key of a network, shared by both sections so a claimed network visibly moves between them. */
internal val NetworkKey.itemKey: String
    get() = when (this) {
        is NetworkKey.Ssid -> "ssid:$ssid"
        is NetworkKey.HiddenBssid -> "bssid:$bssid"
    }
