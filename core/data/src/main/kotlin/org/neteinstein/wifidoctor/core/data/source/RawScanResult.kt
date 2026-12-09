package org.neteinstein.wifidoctor.core.data.source

/**
 * Framework independent snapshot of an [android.net.wifi.ScanResult], so mapping logic can be
 * unit tested on the JVM.
 */
data class RawScanResult(
    val bssid: String?,
    val ssid: String?,
    val capabilities: String?,
    val frequencyMhz: Int,
    val centerFrequency0Mhz: Int,
    val centerFrequency1Mhz: Int,
    /** One of the `ScanResult.CHANNEL_WIDTH_*` constants. */
    val channelWidth: Int,
    val levelDbm: Int,
    /** One of the `ScanResult.WIFI_STANDARD_*` constants. */
    val wifiStandard: Int,
    /** How long ago the access point was last seen, in milliseconds. */
    val ageMillis: Long,
    /** Whether it answers Wi-Fi RTT ranging requests (IEEE 802.11mc or 802.11az). */
    val supportsRtt: Boolean = false,
)

/** Framework independent snapshot of a [android.net.wifi.WifiInfo]. */
data class RawConnectionInfo(
    val ssid: String?,
    val bssid: String?,
    val frequencyMhz: Int,
    val rssiDbm: Int,
    val linkSpeedMbps: Int,
    val wifiStandard: Int,
    /** The default gateway (the router) of the Wi-Fi network, from its link properties. */
    val gatewayAddress: String? = null,
)
