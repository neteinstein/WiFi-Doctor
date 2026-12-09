package org.neteinstein.wifidoctor.feature.tracker.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/** The signal tracker; without a [bssid] it starts by asking which access point to look for. */
@Serializable
data class SignalTrackerRoute(val bssid: String? = null) : NavKey
