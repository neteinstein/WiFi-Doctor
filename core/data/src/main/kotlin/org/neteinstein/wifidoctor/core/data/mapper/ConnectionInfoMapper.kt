package org.neteinstein.wifidoctor.core.data.mapper

import org.neteinstein.wifidoctor.core.data.source.RawConnectionInfo
import org.neteinstein.wifidoctor.core.model.ConnectedNetwork
import org.neteinstein.wifidoctor.core.model.WifiBand
import org.neteinstein.wifidoctor.core.model.WifiChannels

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
        txLinkSpeedMbps = raw.txLinkSpeedMbps.takeIf { it > 0 },
        rxLinkSpeedMbps = raw.rxLinkSpeedMbps.takeIf { it > 0 },
        maxLinkSpeedMbps = maxOf(raw.maxTxLinkSpeedMbps, raw.maxRxLinkSpeedMbps).takeIf { it > 0 },
    )

    private companion object {
        /** Returned by the OS instead of the real BSSID when the app lacks location access. */
        const val REDACTED_BSSID = "02:00:00:00:00:00"
    }
}
