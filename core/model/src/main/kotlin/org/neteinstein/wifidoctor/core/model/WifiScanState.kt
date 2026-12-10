package org.neteinstein.wifidoctor.core.model

/** One scan as the OS delivered it. */
data class ScanSample(val timeMillis: Long, val networks: List<WifiNetwork>)

/** Latest known state of the Wi-Fi environment around the device. */
data class WifiScanState(
    val networks: List<WifiNetwork> = emptyList(),
    val lastUpdatedMillis: Long? = null,
    val isScanning: Boolean = false,
    val isWifiEnabled: Boolean = true,
    val supportedBands: Set<WifiBand> = WifiBand.entries.toSet(),
    /**
     * The last [MAX_RECENT_SCANS] scans, oldest first, ending with the one [networks] comes from. Kept in
     * memory only, so advice can rest on several scans instead of the latest alone.
     */
    val recentScans: List<ScanSample> = emptyList(),
) {
    val hasResults: Boolean get() = lastUpdatedMillis != null

    companion object {
        /** A little over two minutes of automatic scans: enough to average, recent enough to still be true. */
        const val MAX_RECENT_SCANS = 5
    }
}

/**
 * How far the picture of the surroundings can be trusted. A single scan reads signals a few dB off and
 * misses some access points, so advice firms up once several scans taken in one spot agree.
 *
 * @property scanCount scans the picture is averaged over: those taken where the phone is now.
 * @property hasMoved the signals shifted so much that the scans before these were taken somewhere else.
 */
data class ScanStability(val scanCount: Int, val hasMoved: Boolean = false) {
    val isSettled: Boolean get() = scanCount >= SETTLED_SCANS

    companion object {
        /** Scans in one spot before advice counts as firm. */
        const val SETTLED_SCANS = 3

        val SETTLED = ScanStability(scanCount = SETTLED_SCANS)
    }
}

/** The surroundings averaged over the scans taken where the phone is now. */
data class SteadyScan(val networks: List<WifiNetwork>, val stability: ScanStability)

/** Outcome of asking the OS to start a new scan. */
enum class ScanRequestResult {
    STARTED,

    /** Android limits foreground apps to 4 scans every 2 minutes; cached results are still delivered. */
    THROTTLED,
    WIFI_DISABLED,
    PERMISSION_DENIED,

    /** Android withholds Wi-Fi scan results while system Location is off. */
    LOCATION_DISABLED,
}
