package org.neteinstein.wifidoctor.feature.mynetworks

import org.junit.Test
import org.neteinstein.wifidoctor.core.model.NetworkKey
import org.neteinstein.wifidoctor.core.model.OwnedNetworks
import org.neteinstein.wifidoctor.core.model.ScanStability
import org.neteinstein.wifidoctor.core.model.groupByNetwork
import org.neteinstein.wifidoctor.core.model.networkKeyIn
import org.neteinstein.wifidoctor.core.screenshottesting.SampleNetworks
import org.neteinstein.wifidoctor.core.screenshottesting.ScreenshotTest
import org.neteinstein.wifidoctor.core.screenshottesting.TABLET
import org.robolectric.annotation.Config

class MyNetworksScreenshotTest : ScreenshotTest() {
    /** The screen's state for a scan of [SampleNetworks] where the user owns [owned]. */
    private fun state(owned: OwnedNetworks): MyNetworksUiState {
        val networks = SampleNetworks.all
        val connectedKey = SampleNetworks.connected.networkKeyIn(networks)
        return MyNetworksUiState(
            isLoading = false,
            report = SampleNetworks.report(owned),
            candidates = networks
                .filterNot(owned::isOwned)
                .groupByNetwork()
                .map { NetworkCandidate(it, isConnected = it.key == connectedKey) }
                .sortedByDescending { it.isConnected },
            bandNetworks = networks.groupBy { it.band },
            connectedKey = connectedKey,
        )
    }

    @Test
    fun myNetworks() = snapshotLightAndDark("my_networks") {
        MyNetworksScreen(state = state(SampleNetworks.owned), onOwnedChange = { _: NetworkKey, _: Boolean -> })
    }

    @Test
    @Config(qualifiers = TABLET)
    fun myNetworksTablet() = snapshotLightAndDark("my_networks_tablet") {
        MyNetworksScreen(state = state(SampleNetworks.owned), onOwnedChange = { _: NetworkKey, _: Boolean -> })
    }

    @Test
    fun myNetworksMeasuring() = snapshotLightAndDark("my_networks_measuring") {
        MyNetworksScreen(
            state = state(SampleNetworks.owned).copy(stability = ScanStability(scanCount = 2)),
            onOwnedChange = { _: NetworkKey, _: Boolean -> },
        )
    }

    @Test
    fun myNetworksMoved() = snapshotLightAndDark("my_networks_moved") {
        MyNetworksScreen(
            state = state(SampleNetworks.owned).copy(stability = ScanStability(scanCount = 1, hasMoved = true)),
            onOwnedChange = { _: NetworkKey, _: Boolean -> },
        )
    }

    @Test
    fun myNetworksIntro() = snapshotLightAndDark("my_networks_intro") {
        MyNetworksScreen(state = state(OwnedNetworks()), onOwnedChange = { _: NetworkKey, _: Boolean -> })
    }

    @Test
    fun myNetworksLoading() = snapshotLightAndDark("my_networks_loading") {
        MyNetworksScreen(state = MyNetworksUiState(), onOwnedChange = { _: NetworkKey, _: Boolean -> })
    }
}
