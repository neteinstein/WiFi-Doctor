package org.neteinstein.wifidoctor.core.model

/** A signal that moved by at least [ScanLogEntry.SIGNAL_CHANGE_DB] since the previous scan. */
data class SignalChange(val network: WifiNetwork, val previousDbm: Int) {
    val deltaDb: Int get() = network.rssiDbm - previousDbm
}

/**
 * One scan as it arrived, compared with the one before it.
 *
 * @property appeared access points heard now but not in the previous scan.
 * @property disappeared access points of the previous scan missing from this one.
 */
data class ScanLogEntry(
    val timeMillis: Long,
    val networks: List<WifiNetwork>,
    val appeared: List<WifiNetwork> = emptyList(),
    val disappeared: List<WifiNetwork> = emptyList(),
    val signalChanges: List<SignalChange> = emptyList(),
) {
    val networkCount: Int get() = networks.size

    val countsByBand: Map<WifiBand, Int> get() = networks.groupingBy { it.band }.eachCount()

    val hasChanges: Boolean get() = appeared.isNotEmpty() || disappeared.isNotEmpty() || signalChanges.isNotEmpty()

    companion object {
        /** Smaller moves are measurement noise. */
        const val SIGNAL_CHANGE_DB = 6

        /** Entries kept: about an hour of throttled scans. */
        const val MAX_ENTRIES = 120
    }
}
