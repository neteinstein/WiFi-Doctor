package org.neteinstein.wifidoctor.core.model

/** The access point the device is currently associated with. SSID/BSSID may be redacted by the OS. */
data class ConnectedNetwork(
    val ssid: String?,
    val bssid: String?,
    val frequencyMhz: Int,
    val band: WifiBand?,
    val channel: Int?,
    val rssiDbm: Int,
    val linkSpeedMbps: Int?,
    val standard: WifiStandard,
    /** The router's IP address (the network's default gateway), when known. */
    val gatewayAddress: String? = null,
    /** Current speed from the phone to the access point (upload direction). */
    val txLinkSpeedMbps: Int? = null,
    /** Current speed from the access point to the phone (download direction). */
    val rxLinkSpeedMbps: Int? = null,
    /** The fastest the phone and access point agreed they could go, in either direction. */
    val maxLinkSpeedMbps: Int? = null,
) {
    val signalStrength: SignalStrength get() = SignalStrength.fromRssi(rssiDbm)
}
