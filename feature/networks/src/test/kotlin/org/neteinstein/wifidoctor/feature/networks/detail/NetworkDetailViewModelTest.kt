package org.neteinstein.wifidoctor.feature.networks.detail

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.neteinstein.wifidoctor.core.domain.usecase.GetOptimizationReportUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.ObserveNetworkUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.ObserveOptimizationReportUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.ObserveOwnedNetworksUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.ObserveScanStateUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.SetNetworkOwnedUseCase
import org.neteinstein.wifidoctor.core.model.NetworkKey
import org.neteinstein.wifidoctor.core.model.OptimizationTip
import org.neteinstein.wifidoctor.core.testing.FakeOwnedNetworksRepository
import org.neteinstein.wifidoctor.core.testing.FakeWifiScanRepository
import org.neteinstein.wifidoctor.core.testing.MainDispatcherRule
import org.neteinstein.wifidoctor.core.testing.collectInBackground
import org.neteinstein.wifidoctor.core.testing.testNetwork

class NetworkDetailViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val scanRepository = FakeWifiScanRepository()
    private val ownedRepository = FakeOwnedNetworksRepository()

    private fun viewModel(bssid: String = "AA") = NetworkDetailViewModel(
        bssid = bssid,
        observeNetwork = ObserveNetworkUseCase(scanRepository),
        observeOptimizationReport = ObserveOptimizationReportUseCase(
            observeScanState = ObserveScanStateUseCase(scanRepository),
            observeOwnedNetworks = ObserveOwnedNetworksUseCase(ownedRepository),
            getOptimizationReport = GetOptimizationReportUseCase(),
        ),
        setNetworkOwned = SetNetworkOwnedUseCase(ownedRepository),
    )

    @Test
    fun `starts loading`() {
        assertEquals(NetworkDetailUiState.Loading, viewModel().uiState.value)
    }

    @Test
    fun `reports unknown networks as not found`() = runTest {
        val viewModel = viewModel()
        collectInBackground(viewModel.uiState)

        assertEquals(NetworkDetailUiState.NotFound, viewModel.uiState.value)
    }

    @Test
    fun `keeps the last known data when the network goes out of range`() = runTest {
        val target = testNetwork(bssid = "aa", channel = 6)
        val neighbour = testNetwork(bssid = "bb", channel = 4)
        scanRepository.emitNetworks(listOf(target, neighbour))
        val viewModel = viewModel()
        collectInBackground(viewModel.uiState)

        val content = assertIs<NetworkDetailUiState.Content>(viewModel.uiState.value)
        assertFalse(content.isOutOfRange)
        assertEquals(target, content.details.network)
        assertEquals(listOf(neighbour), content.details.overlappingNetworks)

        scanRepository.emitNetworks(listOf(neighbour))
        val outOfRange = assertIs<NetworkDetailUiState.Content>(viewModel.uiState.value)
        assertTrue(outOfRange.isOutOfRange)
        assertEquals(target, outOfRange.details.network)

        scanRepository.emitNetworks(listOf(target))
        assertFalse(assertIs<NetworkDetailUiState.Content>(viewModel.uiState.value).isOutOfRange)
    }

    @Test
    fun `marking the network as owned brings in its tips`() = runTest {
        val target = testNetwork(bssid = "aa", channel = 3)
        val neighbour = testNetwork(bssid = "bb", ssid = "Neighbour", channel = 1)
        scanRepository.emitNetworks(listOf(target, neighbour))
        val viewModel = viewModel()
        collectInBackground(viewModel.uiState)

        val neighbourView = assertIs<NetworkDetailUiState.Content>(viewModel.uiState.value)
        assertFalse(neighbourView.isOwned)
        assertTrue(neighbourView.tips.isEmpty())

        viewModel.setOwned(true)

        assertEquals(setOf(NetworkKey.Ssid("Home")), ownedRepository.ownedNetworks.value.keys)
        val owned = assertIs<NetworkDetailUiState.Content>(viewModel.uiState.value)
        assertTrue(owned.isOwned)
        assertEquals(setOf("aa"), owned.ownedBssids)
        assertTrue(owned.tips.any { it is OptimizationTip.ChangeChannel })

        viewModel.setOwned(false)
        assertFalse(assertIs<NetworkDetailUiState.Content>(viewModel.uiState.value).isOwned)
        assertTrue(ownedRepository.ownedNetworks.value.isEmpty)
    }

    @Test
    fun `ownership changes are ignored before the network is known`() = runTest {
        val viewModel = viewModel()
        viewModel.setOwned(true)

        assertTrue(ownedRepository.ownedNetworks.value.isEmpty)
    }
}
