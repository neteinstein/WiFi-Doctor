package com.neteinstein.wifidoctor.core.testing

import com.neteinstein.wifidoctor.core.model.ChannelWidth
import com.neteinstein.wifidoctor.core.model.ConnectedNetwork
import com.neteinstein.wifidoctor.core.model.FrequencyRange
import com.neteinstein.wifidoctor.core.model.NetworkKey
import com.neteinstein.wifidoctor.core.model.OwnedNetworks
import com.neteinstein.wifidoctor.core.model.WifiBand
import com.neteinstein.wifidoctor.core.model.WifiChannels
import com.neteinstein.wifidoctor.core.model.WifiNetwork
import com.neteinstein.wifidoctor.core.model.WifiSecurity
import com.neteinstein.wifidoctor.core.model.WifiStandard

/**
 * Builds a [WifiNetwork] whose occupied spectrum is centred on [centerChannel] (defaults to the primary
 * [channel]), mirroring how a real access point advertises bonded channels.
 */
fun testNetwork(
    bssid: String = "aa:bb:cc:dd:ee:01",
    ssid: String = "Home",
    channel: Int = 6,
    band: WifiBand = WifiBand.GHZ_2_4,
    width: ChannelWidth = ChannelWidth.MHZ_20,
    rssiDbm: Int = -50,
    security: WifiSecurity = WifiSecurity.WPA2,
    standard: WifiStandard = WifiStandard.WIFI_6,
    centerChannel: Int = channel,
    lastSeenMillis: Long = 0L,
): WifiNetwork {
    val frequency = WifiChannels.frequencyFromChannel(channel, band)
    val center = WifiChannels.frequencyFromChannel(centerChannel, band)
    return WifiNetwork(
        bssid = bssid,
        ssid = ssid,
        band = band,
        frequencyMhz = frequency,
        channel = channel,
        channelWidth = width,
        occupiedRanges = listOf(FrequencyRange.centeredAt(center, width.segmentWidthMhz)),
        rssiDbm = rssiDbm,
        security = security,
        standard = standard,
        lastSeenMillis = lastSeenMillis,
    )
}

fun testConnectedNetwork(
    ssid: String? = "Home",
    bssid: String? = "aa:bb:cc:dd:ee:01",
    channel: Int = 6,
    band: WifiBand = WifiBand.GHZ_2_4,
    rssiDbm: Int = -50,
    gatewayAddress: String? = "192.168.1.1",
): ConnectedNetwork = ConnectedNetwork(
    ssid = ssid,
    bssid = bssid,
    frequencyMhz = WifiChannels.frequencyFromChannel(channel, band),
    band = band,
    channel = channel,
    rssiDbm = rssiDbm,
    linkSpeedMbps = 866,
    standard = WifiStandard.WIFI_6,
    gatewayAddress = gatewayAddress,
)

/** Owned networks matching these SSIDs. */
fun ownedSsids(vararg ssids: String): OwnedNetworks = OwnedNetworks(ssids.map { NetworkKey.Ssid(it) }.toSet())
