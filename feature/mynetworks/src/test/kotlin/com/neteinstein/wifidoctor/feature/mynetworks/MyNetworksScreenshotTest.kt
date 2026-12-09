package com.neteinstein.wifidoctor.feature.mynetworks

import com.neteinstein.wifidoctor.core.model.NetworkKey
import com.neteinstein.wifidoctor.core.model.OwnedNetworks
import com.neteinstein.wifidoctor.core.model.groupByNetwork
import com.neteinstein.wifidoctor.core.model.networkKeyIn
import com.neteinstein.wifidoctor.core.screenshottesting.SampleNetworks
import com.neteinstein.wifidoctor.core.screenshottesting.ScreenshotTest
import com.neteinstein.wifidoctor.core.screenshottesting.TABLET
import org.junit.Test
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
    fun myNetworksIntro() = snapshotLightAndDark("my_networks_intro") {
        MyNetworksScreen(state = state(OwnedNetworks()), onOwnedChange = { _: NetworkKey, _: Boolean -> })
    }

    @Test
    fun myNetworksLoading() = snapshotLightAndDark("my_networks_loading") {
        MyNetworksScreen(state = MyNetworksUiState(), onOwnedChange = { _: NetworkKey, _: Boolean -> })
    }
}
