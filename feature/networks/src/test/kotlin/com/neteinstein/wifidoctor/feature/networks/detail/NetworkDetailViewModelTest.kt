package com.neteinstein.wifidoctor.feature.networks.detail

import com.neteinstein.wifidoctor.core.domain.usecase.ObserveNetworkUseCase
import com.neteinstein.wifidoctor.core.testing.FakeWifiScanRepository
import com.neteinstein.wifidoctor.core.testing.MainDispatcherRule
import com.neteinstein.wifidoctor.core.testing.collectInBackground
import com.neteinstein.wifidoctor.core.testing.testNetwork
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

class NetworkDetailViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val scanRepository = FakeWifiScanRepository()

    private fun viewModel(bssid: String = "AA") = NetworkDetailViewModel(bssid, ObserveNetworkUseCase(scanRepository))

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
}
