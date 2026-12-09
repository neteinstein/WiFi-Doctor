package com.neteinstein.wifidoctor.core.model

/** Latest known state of the Wi-Fi environment around the device. */
data class WifiScanState(
    val networks: List<WifiNetwork> = emptyList(),
    val lastUpdatedMillis: Long? = null,
    val isScanning: Boolean = false,
    val isWifiEnabled: Boolean = true,
    val supportedBands: Set<WifiBand> = WifiBand.entries.toSet(),
) {
    val hasResults: Boolean get() = lastUpdatedMillis != null
}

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
