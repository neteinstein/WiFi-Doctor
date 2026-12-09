package org.neteinstein.wifidoctor.feature.networks

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.remember
import org.junit.Test
import org.neteinstein.wifidoctor.core.domain.usecase.AssessSignalUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.FilterNetworksUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.NetworkFilter
import org.neteinstein.wifidoctor.core.domain.usecase.NetworkWithNeighbours
import org.neteinstein.wifidoctor.core.model.AuthKeyManagement
import org.neteinstein.wifidoctor.core.model.BeaconElement
import org.neteinstein.wifidoctor.core.model.BeaconInfo
import org.neteinstein.wifidoctor.core.model.Cipher
import org.neteinstein.wifidoctor.core.model.ElementKind
import org.neteinstein.wifidoctor.core.model.ManagementFrameProtection
import org.neteinstein.wifidoctor.core.model.RoamingFeature
import org.neteinstein.wifidoctor.core.model.ScanLogEntry
import org.neteinstein.wifidoctor.core.model.SignalChange
import org.neteinstein.wifidoctor.core.model.WifiBand
import org.neteinstein.wifidoctor.core.screenshottesting.SCREENSHOT_NOW_MILLIS
import org.neteinstein.wifidoctor.core.screenshottesting.SampleNetworks
import org.neteinstein.wifidoctor.core.screenshottesting.ScreenshotTest
import org.neteinstein.wifidoctor.core.testing.testConnectedNetwork
import org.neteinstein.wifidoctor.feature.networks.detail.NetworkDetailScreen
import org.neteinstein.wifidoctor.feature.networks.detail.NetworkDetailUiState
import org.neteinstein.wifidoctor.feature.networks.list.NetworksScreen
import org.neteinstein.wifidoctor.feature.networks.list.NetworksUiState
import org.neteinstein.wifidoctor.feature.networks.log.ScanLogScreen
import org.neteinstein.wifidoctor.feature.networks.log.ScanLogUiState

class NetworksScreenshotTest : ScreenshotTest() {
    @Test
    fun networks() = snapshotLightAndDark("networks") {
        val networks = SampleNetworks.all
        NetworksScreen(
            state = NetworksUiState(
                isLoading = false,
                networks = FilterNetworksUseCase()(networks, NetworkFilter()),
                totalCount = networks.size,
                countsByBand = WifiBand.entries.associateWith { band -> networks.count { it.band == band } },
                lastUpdatedMillis = SCREENSHOT_NOW_MILLIS,
                ownedBssids = SampleNetworks.report().ownedBssids,
                hasOwnedNetworks = true,
            ),
            snackbarHostState = remember { SnackbarHostState() },
            onRefresh = {},
            onQueryChange = {},
            onBandFilterChange = {},
            onSortOrderChange = {},
            onNetworkClick = {},
        )
    }

    @Test
    fun networkDetail() = snapshotLightAndDark("network_detail") {
        val network = SampleNetworks.all.first()
        val bandNetworks = SampleNetworks.all.filter { it.band == network.band }
        NetworkDetailScreen(
            bssid = network.bssid,
            state = NetworkDetailUiState.Content(
                NetworkWithNeighbours(
                    network = network,
                    bandNetworks = bandNetworks,
                    overlappingNetworks = bandNetworks
                        .filter { other -> other.bssid != network.bssid && network.occupiedRanges.any(other::overlaps) }
                        .sortedByDescending { it.rssiDbm },
                ),
                assessment = AssessSignalUseCase()(network.rssiDbm, network, SampleNetworks.all),
            ),
            onBack = {},
        )
    }

    @Test
    fun networkDetailOwned() = snapshotLightAndDark("network_detail_owned") {
        val report = SampleNetworks.report()
        val network = SampleNetworks.all.first { it.ssid == "Home" }
        val bandNetworks = SampleNetworks.all.filter { it.band == network.band }
        NetworkDetailScreen(
            bssid = network.bssid,
            state = NetworkDetailUiState.Content(
                details = NetworkWithNeighbours(
                    network = network,
                    bandNetworks = bandNetworks,
                    overlappingNetworks = bandNetworks
                        .filter { other -> other.bssid != network.bssid && network.occupiedRanges.any(other::overlaps) }
                        .sortedByDescending { it.rssiDbm },
                ),
                isOwned = true,
                tips = report.tipsFor(network.bssid),
                ownedBssids = report.ownedBssids,
                assessment = AssessSignalUseCase()(network.rssiDbm, network, SampleNetworks.all),
            ),
            onBack = {},
        )
    }

    /** Connected to the 5 GHz access point, with what its beacon announces. */
    @Test
    fun networkDetailConnected() = snapshotLightAndDark("network_detail_connected") {
        val beacon = BeaconInfo(
            stationCount = 9,
            channelUtilization = 0.34f,
            countryCode = "PT",
            dtimPeriod = 3,
            basicRatesMbps = listOf(6f, 12f, 24f),
            maxSpatialStreams = 4,
            transmitPowerDbm = 20,
            authKeyManagement = setOf(AuthKeyManagement.SAE, AuthKeyManagement.PSK),
            pairwiseCiphers = setOf(Cipher.CCMP),
            groupCipher = Cipher.CCMP,
            managementFrameProtection = ManagementFrameProtection.OPTIONAL,
            roaming = setOf(RoamingFeature.NEIGHBOR_REPORTS, RoamingFeature.BSS_TRANSITION),
            hasWps = true,
            hasWmm = true,
            vendors = listOf("Broadcom"),
            elements = listOf(
                BeaconElement(0, null, ElementKind.SSID, "486f6d65203547"),
                BeaconElement(1, null, ElementKind.SUPPORTED_RATES, "8c129824b048606c"),
                BeaconElement(11, null, ElementKind.BSS_LOAD, "0900570000"),
                BeaconElement(48, null, ElementKind.RSN, "0100000fac040100000fac040200000fac02000fac08c000"),
                BeaconElement(255, 35, ElementKind.HE_CAPABILITIES, "0d01080a00000000"),
            ),
        )
        val network = SampleNetworks.all.first { it.ssid == "Home 5G" }.copy(beacon = beacon)
        val bandNetworks = SampleNetworks.all.filter { it.band == network.band }
        val connected = testConnectedNetwork(ssid = network.ssid, bssid = network.bssid, channel = 36, band = WifiBand.GHZ_5, rssiDbm = -55)
            .copy(rxLinkSpeedMbps = 864, maxLinkSpeedMbps = 1201)
        NetworkDetailScreen(
            bssid = network.bssid,
            state = NetworkDetailUiState.Content(
                details = NetworkWithNeighbours(
                    network = network,
                    bandNetworks = bandNetworks,
                    overlappingNetworks = bandNetworks
                        .filter { other -> other.bssid != network.bssid && network.occupiedRanges.any(other::overlaps) }
                        .sortedByDescending { it.rssiDbm },
                    sameNameNetworks = SampleNetworks.all.filter { it.ssid == "Home 5G" && it.bssid != network.bssid },
                ),
                assessment = AssessSignalUseCase()(connected.rssiDbm, network, SampleNetworks.all, connected),
                isConnected = true,
            ),
            onBack = {},
        )
    }

    /** Walking out of the flat: networks fade and new ones appear in the stairwell. */
    @Test
    fun scanLog() = snapshotLightAndDark("scan_log") {
        val networks = SampleNetworks.all
        val log = listOf(
            ScanLogEntry(SCREENSHOT_NOW_MILLIS - 150_000, networks),
            ScanLogEntry(SCREENSHOT_NOW_MILLIS - 120_000, networks),
            ScanLogEntry(
                timeMillis = SCREENSHOT_NOW_MILLIS - 30_000,
                networks = networks.drop(2),
                disappeared = networks.take(2),
                signalChanges = networks.drop(4).take(2).map { SignalChange(it, it.rssiDbm - 9) },
            ),
            ScanLogEntry(
                timeMillis = SCREENSHOT_NOW_MILLIS - 2_000,
                networks = networks,
                appeared = networks.take(2),
                signalChanges = listOf(SignalChange(networks[6], networks[6].rssiDbm + 12)),
            ),
        ).reversed()
        ScanLogScreen(state = ScanLogUiState(log), onBack = {})
    }
}
