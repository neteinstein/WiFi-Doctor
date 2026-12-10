package org.neteinstein.wifidoctor.feature.signal.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/** Live signal meter of the connected network: walk around to find weak spots. */
@Serializable
data object SignalMeterRoute : NavKey

/** Looks for clues of non-Wi-Fi interference on the connected network's channel. */
@Serializable
data object InterferenceRoute : NavKey
