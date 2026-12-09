package com.neteinstein.wifidoctor.core.screenshottesting

import com.neteinstein.wifidoctor.core.domain.usecase.GetOptimizationReportUseCase
import com.neteinstein.wifidoctor.core.model.ChannelWidth
import com.neteinstein.wifidoctor.core.model.LatencyReport
import com.neteinstein.wifidoctor.core.model.LatencySnapshot
import com.neteinstein.wifidoctor.core.model.LatencyTarget
import com.neteinstein.wifidoctor.core.model.OptimizationReport
import com.neteinstein.wifidoctor.core.model.OwnedNetworks
import com.neteinstein.wifidoctor.core.model.WifiBand
import com.neteinstein.wifidoctor.core.model.WifiNetwork
import com.neteinstein.wifidoctor.core.model.WifiSecurity
import com.neteinstein.wifidoctor.core.model.WifiStandard
import com.neteinstein.wifidoctor.core.testing.ownedSsids
import com.neteinstein.wifidoctor.core.testing.testConnectedNetwork
import com.neteinstein.wifidoctor.core.testing.testNetwork

/** A realistic apartment-block scan across all three bands, for screenshots. */
object SampleNetworks {
    val all: List<WifiNetwork> = listOf(
        // 2.4 GHz: the usual pile-up on 1, 6 and 11, plus a 40 MHz neighbour.
        testNetwork("a0:00:00:00:00:01", "Home", channel = 6, rssiDbm = -48, security = WifiSecurity.WPA3),
        testNetwork("a0:00:00:00:00:02", "Vodafone-7F21", channel = 6, rssiDbm = -63),
        testNetwork(
            "a0:00:00:00:00:03",
            "MEO-WiFi",
            channel = 6,
            rssiDbm = -77,
            security = WifiSecurity.OPEN,
            standard = WifiStandard.WIFI_4,
        ),
        testNetwork("a0:00:00:00:00:04", "Pixel hotspot", channel = 11, rssiDbm = -58),
        testNetwork("a0:00:00:00:00:05", "NOS-21B3", channel = 11, rssiDbm = -71, standard = WifiStandard.WIFI_5),
        testNetwork("a0:00:00:00:00:06", "", channel = 1, rssiDbm = -82),
        testNetwork(
            "a0:00:00:00:00:07",
            "Printer-Direct",
            channel = 3,
            width = ChannelWidth.MHZ_40,
            centerChannel = 5,
            rssiDbm = -69,
            standard = WifiStandard.WIFI_4,
        ),
        // 5 GHz: wide channels, one on DFS.
        testNetwork(
            "b0:00:00:00:00:01",
            "Home 5G",
            band = WifiBand.GHZ_5,
            channel = 36,
            width = ChannelWidth.MHZ_80,
            centerChannel = 42,
            rssiDbm = -55,
            security = WifiSecurity.WPA3,
        ),
        testNetwork(
            "b0:00:00:00:00:02",
            "Vodafone-7F21-5G",
            band = WifiBand.GHZ_5,
            channel = 44,
            width = ChannelWidth.MHZ_80,
            centerChannel = 42,
            rssiDbm = -68,
        ),
        testNetwork(
            "b0:00:00:00:00:03",
            "Office",
            band = WifiBand.GHZ_5,
            channel = 100,
            width = ChannelWidth.MHZ_160,
            centerChannel = 114,
            rssiDbm = -74,
            security = WifiSecurity.ENTERPRISE,
        ),
        testNetwork(
            "b0:00:00:00:00:04",
            "NOS-21B3-5G",
            band = WifiBand.GHZ_5,
            channel = 149,
            width = ChannelWidth.MHZ_80,
            centerChannel = 155,
            rssiDbm = -79,
            standard = WifiStandard.WIFI_5,
        ),
        // 6 GHz: Wi-Fi 6E and 7.
        testNetwork(
            "c0:00:00:00:00:01",
            "Home 6E",
            band = WifiBand.GHZ_6,
            channel = 37,
            width = ChannelWidth.MHZ_160,
            centerChannel = 47,
            rssiDbm = -61,
            security = WifiSecurity.WPA3,
        ),
        testNetwork(
            "c0:00:00:00:00:02",
            "Neighbour Wi-Fi 7",
            band = WifiBand.GHZ_6,
            channel = 69,
            width = ChannelWidth.MHZ_320,
            centerChannel = 63,
            rssiDbm = -76,
            security = WifiSecurity.WPA3,
            standard = WifiStandard.WIFI_7,
        ),
    )

    val connected = testConnectedNetwork(ssid = "Home", bssid = "a0:00:00:00:00:01", channel = 6, rssiDbm = -48)

    /** Half a minute of ping: a snappy router, and an internet path with one lost probe and a few spikes. */
    val latency = LatencySnapshot(
        router = LatencyReport(
            LatencyTarget.ROUTER,
            "192.168.1.1",
            listOf(
                3.1f, 2.8f, 4.2f, 3.5f, 2.9f, 3.3f, 12.4f, 3.0f, 2.7f, 3.8f, 3.2f, 2.9f, 3.4f, 3.1f, 4.8f,
                3.0f, 2.8f, 3.3f, 3.6f, 3.1f, 2.9f, 3.2f, 3.0f, 5.1f, 3.2f, 2.9f, 3.1f, 3.4f, 3.0f, 3.2f,
            ),
        ),
        internet = LatencyReport(
            LatencyTarget.INTERNET,
            "1.1.1.1",
            listOf(
                18.2f, 19.5f, 17.9f, 21.3f, 18.8f, 24.6f, 19.1f, 18.4f, null, 19.9f, 22.7f, 18.6f, 19.3f, 35.2f, 20.1f,
                18.9f, 19.6f, 18.3f, 21.0f, 19.4f, 18.7f, 26.8f, 19.2f, 18.5f, 20.3f, 19.0f, 18.8f, 22.1f, 19.7f, 18.6f,
            ),
        ),
    )

    /** The user's own router, one SSID per band; everything else is a neighbour. */
    val owned: OwnedNetworks = ownedSsids("Home", "Home 5G", "Home 6E")

    /** Optimisation advice for [owned] against the rest of the scan. */
    fun report(owned: OwnedNetworks = this.owned): OptimizationReport = GetOptimizationReportUseCase()(all, owned, WifiBand.entries.toSet())
}
