package com.neteinstein.wifidoctor.core.data.mapper

import com.neteinstein.wifidoctor.core.data.source.RawConnectionInfo
import com.neteinstein.wifidoctor.core.model.ConnectedNetwork
import com.neteinstein.wifidoctor.core.model.WifiBand
import com.neteinstein.wifidoctor.core.model.WifiChannels

class ConnectionInfoMapper {
    fun map(raw: RawConnectionInfo): ConnectedNetwork = ConnectedNetwork(
        ssid = SsidDecoder.decode(raw.ssid).ifBlank { null },
        bssid = raw.bssid?.lowercase()?.takeUnless { it == REDACTED_BSSID || it.isBlank() },
        frequencyMhz = raw.frequencyMhz,
        band = WifiBand.fromFrequency(raw.frequencyMhz),
        channel = WifiChannels.channelFromFrequency(raw.frequencyMhz),
        rssiDbm = raw.rssiDbm,
        linkSpeedMbps = raw.linkSpeedMbps.takeIf { it > 0 },
        standard = WifiConstants.wifiStandard(raw.wifiStandard),
        // An IPv6 link-local gateway carries its interface ("fe80::1%wlan0"), which pinging needs.
        gatewayAddress = raw.gatewayAddress?.trim()?.takeIf { it.isNotEmpty() },
    )

    private companion object {
        /** Returned by the OS instead of the real BSSID when the app lacks location access. */
        const val REDACTED_BSSID = "02:00:00:00:00:00"
    }
}
