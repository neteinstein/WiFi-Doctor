package com.neteinstein.wifidoctor.core.model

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
) {
    val signalStrength: SignalStrength get() = SignalStrength.fromRssi(rssiDbm)
}
