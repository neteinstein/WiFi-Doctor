package org.neteinstein.wifidoctor.feature.networks.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

@Serializable
data object NetworksRoute : NavKey

@Serializable
data class NetworkDetailRoute(val bssid: String) : NavKey

@Serializable
data object ScanLogRoute : NavKey
