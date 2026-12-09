package com.neteinstein.wifidoctor.feature.networks

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.remember
import com.neteinstein.wifidoctor.core.domain.usecase.FilterNetworksUseCase
import com.neteinstein.wifidoctor.core.domain.usecase.NetworkFilter
import com.neteinstein.wifidoctor.core.domain.usecase.NetworkWithNeighbours
import com.neteinstein.wifidoctor.core.model.WifiBand
import com.neteinstein.wifidoctor.core.screenshottesting.SCREENSHOT_NOW_MILLIS
import com.neteinstein.wifidoctor.core.screenshottesting.SampleNetworks
import com.neteinstein.wifidoctor.core.screenshottesting.ScreenshotTest
import com.neteinstein.wifidoctor.feature.networks.detail.NetworkDetailScreen
import com.neteinstein.wifidoctor.feature.networks.detail.NetworkDetailUiState
import com.neteinstein.wifidoctor.feature.networks.list.NetworksScreen
import com.neteinstein.wifidoctor.feature.networks.list.NetworksUiState
import org.junit.Test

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
            ),
            onBack = {},
        )
    }
}
