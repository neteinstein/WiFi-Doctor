package org.neteinstein.wifidoctor.feature.networks.list

import app.cash.turbine.test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.neteinstein.wifidoctor.core.domain.usecase.FilterNetworksUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.NetworkSortOrder
import org.neteinstein.wifidoctor.core.domain.usecase.ObserveOwnedNetworksUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.ObservePeriodicScanUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.ObserveScanStateUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.RequestScanUseCase
import org.neteinstein.wifidoctor.core.model.ScanRequestResult
import org.neteinstein.wifidoctor.core.model.WifiBand
import org.neteinstein.wifidoctor.core.testing.FakeOwnedNetworksRepository
import org.neteinstein.wifidoctor.core.testing.FakeUserPreferencesRepository
import org.neteinstein.wifidoctor.core.testing.FakeWifiScanRepository
import org.neteinstein.wifidoctor.core.testing.MainDispatcherRule
import org.neteinstein.wifidoctor.core.testing.collectInBackground
import org.neteinstein.wifidoctor.core.testing.ownedSsids
import org.neteinstein.wifidoctor.core.testing.testNetwork

@OptIn(ExperimentalCoroutinesApi::class)
class NetworksViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val scanRepository = FakeWifiScanRepository()
    private val ownedRepository = FakeOwnedNetworksRepository()
    private val viewModel by lazy {
        NetworksViewModel(
            observeScanState = ObserveScanStateUseCase(scanRepository),
            filterNetworks = FilterNetworksUseCase(),
            requestScan = RequestScanUseCase(scanRepository),
            observePeriodicScan = ObservePeriodicScanUseCase(FakeUserPreferencesRepository(), scanRepository),
            observeOwnedNetworks = ObserveOwnedNetworksUseCase(ownedRepository),
        )
    }

    private val networks = listOf(
        testNetwork(bssid = "a", ssid = "Alpha", rssiDbm = -70),
        testNetwork(bssid = "b", ssid = "Bravo", band = WifiBand.GHZ_5, channel = 36, rssiDbm = -40),
        testNetwork(bssid = "c", ssid = "Charlie", band = WifiBand.GHZ_5, channel = 149, rssiDbm = -60),
    )

    @Test
    fun `exposes filtered networks with per band counts`() = runTest {
        collectInBackground(viewModel.uiState)
        assertTrue(viewModel.uiState.value.isLoading)

        scanRepository.emitNetworks(networks)

        with(viewModel.uiState.value) {
            assertFalse(isLoading)
            assertEquals(3, totalCount)
            assertEquals(listOf("b", "c", "a"), this.networks.map { it.bssid })
            assertEquals(mapOf(WifiBand.GHZ_2_4 to 1, WifiBand.GHZ_5 to 2, WifiBand.GHZ_6 to 0), countsByBand)
        }

        viewModel.onBandFilterChange(WifiBand.GHZ_5)
        assertEquals(listOf("b", "c"), viewModel.uiState.value.networks.map { it.bssid })

        viewModel.onSortOrderChange(NetworkSortOrder.CHANNEL)
        assertEquals(NetworkSortOrder.CHANNEL, viewModel.uiState.value.filter.sortOrder)
        assertEquals(listOf("b", "c"), viewModel.uiState.value.networks.map { it.bssid })

        viewModel.onQueryChange("char")
        assertEquals(listOf("c"), viewModel.uiState.value.networks.map { it.bssid })

        viewModel.onBandFilterChange(null)
        viewModel.onQueryChange("")
        assertEquals(3, viewModel.uiState.value.networks.size)
    }

    @Test
    fun `only throttled manual scans are reported`() = runTest {
        viewModel.scanThrottled.test {
            viewModel.refresh()
            expectNoEvents()

            scanRepository.nextScanResult = ScanRequestResult.THROTTLED
            viewModel.refresh()
            awaitItem()
        }
    }

    @Test
    fun `periodic scanning follows the screen lifecycle`() = runTest {
        viewModel.onStart()
        assertEquals(1, scanRepository.scanRequests)

        advanceTimeBy(ObservePeriodicScanUseCase.DEFAULT_INTERVAL_MILLIS + 1)
        assertEquals(2, scanRepository.scanRequests)

        viewModel.onStop()
        advanceTimeBy(ObservePeriodicScanUseCase.DEFAULT_INTERVAL_MILLIS * 2)
        assertEquals(2, scanRepository.scanRequests)
    }

    @Test
    fun `marks owned networks and can show only those`() = runTest {
        collectInBackground(viewModel.uiState)
        scanRepository.emitNetworks(networks)
        assertFalse(viewModel.uiState.value.hasOwnedNetworks)
        assertTrue(viewModel.uiState.value.ownedBssids.isEmpty())

        ownedRepository.ownedNetworks.value = ownedSsids("Bravo")
        assertTrue(viewModel.uiState.value.hasOwnedNetworks)
        assertEquals(setOf("b"), viewModel.uiState.value.ownedBssids)

        viewModel.onOwnedOnlyChange(true)
        assertEquals(listOf("b"), viewModel.uiState.value.networks.map { it.bssid })

        viewModel.onOwnedOnlyChange(false)
        assertEquals(3, viewModel.uiState.value.networks.size)
    }
}
