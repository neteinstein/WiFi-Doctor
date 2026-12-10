package org.neteinstein.wifidoctor.feature.mynetworks

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.neteinstein.wifidoctor.core.domain.usecase.GetOptimizationReportUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.GetSteadyScanUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.ObserveConnectedNetworkUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.ObserveOwnedNetworksUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.ObservePeriodicScanUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.ObserveScanStateUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.SetNetworkOwnedUseCase
import org.neteinstein.wifidoctor.core.model.NetworkKey
import org.neteinstein.wifidoctor.core.model.ScanStability
import org.neteinstein.wifidoctor.core.model.UserPreferences
import org.neteinstein.wifidoctor.core.model.WifiBand
import org.neteinstein.wifidoctor.core.testing.FakeConnectionRepository
import org.neteinstein.wifidoctor.core.testing.FakeOwnedNetworksRepository
import org.neteinstein.wifidoctor.core.testing.FakeUserPreferencesRepository
import org.neteinstein.wifidoctor.core.testing.FakeWifiScanRepository
import org.neteinstein.wifidoctor.core.testing.MainDispatcherRule
import org.neteinstein.wifidoctor.core.testing.collectInBackground
import org.neteinstein.wifidoctor.core.testing.ownedSsids
import org.neteinstein.wifidoctor.core.testing.testConnectedNetwork
import org.neteinstein.wifidoctor.core.testing.testNetwork

@OptIn(ExperimentalCoroutinesApi::class)
class MyNetworksViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val scanRepository = FakeWifiScanRepository()
    private val connectionRepository = FakeConnectionRepository()
    private val ownedRepository = FakeOwnedNetworksRepository()
    private val preferencesRepository = FakeUserPreferencesRepository(UserPreferences(autoScanEnabled = true))

    private val viewModel by lazy {
        MyNetworksViewModel(
            observeScanState = ObserveScanStateUseCase(scanRepository),
            observeConnectedNetwork = ObserveConnectedNetworkUseCase(connectionRepository),
            observeOwnedNetworks = ObserveOwnedNetworksUseCase(ownedRepository),
            getSteadyScan = GetSteadyScanUseCase(),
            getOptimizationReport = GetOptimizationReportUseCase(),
            setNetworkOwned = SetNetworkOwnedUseCase(ownedRepository),
            observePeriodicScan = ObservePeriodicScanUseCase(preferencesRepository, scanRepository),
        )
    }

    private val networks = listOf(
        testNetwork(bssid = "h24", ssid = "Home", channel = 3, rssiDbm = -40),
        testNetwork(bssid = "h5", ssid = "Home", band = WifiBand.GHZ_5, channel = 36, rssiDbm = -50),
        testNetwork(bssid = "n1", ssid = "Neighbour", channel = 1, rssiDbm = -60),
        testNetwork(bssid = "n2", ssid = "Cafe", channel = 11, rssiDbm = -70),
    )

    @Test
    fun `lists every network as a candidate until the user claims one`() = runTest {
        collectInBackground(viewModel.uiState)
        assertTrue(viewModel.uiState.value.isLoading)

        connectionRepository.connectedNetwork.value = testConnectedNetwork(bssid = "n1", ssid = null)
        scanRepository.emitNetworks(networks)

        with(viewModel.uiState.value) {
            assertFalse(isLoading)
            assertFalse(report.hasOwnedNetworks)
            assertEquals(listOf("Neighbour", "Home", "Cafe"), candidates.map { it.group.name })
            assertEquals(NetworkKey.Ssid("Neighbour"), connectedKey)
            assertEquals("Neighbour", assertNotNull(connectedCandidate).group.name)
            assertEquals(listOf(true, false, false), candidates.map { it.isConnected })
            assertEquals(2, candidates.first { it.group.name == "Home" }.group.radios.size)
            assertEquals(setOf(WifiBand.GHZ_2_4, WifiBand.GHZ_5), bandNetworks.keys)
        }
    }

    @Test
    fun `claiming a network moves it into the report with tips`() = runTest {
        collectInBackground(viewModel.uiState)
        scanRepository.emitNetworks(networks)

        viewModel.setOwned(NetworkKey.Ssid("Home"), owned = true)

        with(viewModel.uiState.value) {
            assertEquals(listOf("Home"), report.networks.map { it.group.name })
            assertEquals(listOf("Neighbour", "Cafe"), candidates.map { it.group.name })
            assertTrue(report.tips.isNotEmpty())
            assertTrue(report.score < 100)
            assertNull(connectedCandidate)
        }

        viewModel.setOwned(NetworkKey.Ssid("Home"), owned = false)
        assertFalse(viewModel.uiState.value.report.hasOwnedNetworks)
        assertEquals(3, viewModel.uiState.value.candidates.size)
    }

    @Test
    fun `owned networks out of range stay listed so they can be released`() = runTest {
        ownedRepository.ownedNetworks.value = ownedSsids("Cottage")
        collectInBackground(viewModel.uiState)
        scanRepository.emitNetworks(networks)

        val cottage = viewModel.uiState.value.report.networks.single()
        assertEquals("Cottage", cottage.group.name)
        assertFalse(cottage.group.isInRange)
        assertTrue(cottage.tips.isEmpty())
    }

    @Test
    fun `tips rest on the scans averaged in one spot and settle after a few`() = runTest {
        ownedRepository.ownedNetworks.value = ownedSsids("Home")
        collectInBackground(viewModel.uiState)

        scanRepository.emitNetworks(networks)
        assertEquals(ScanStability(scanCount = 1), viewModel.uiState.value.stability)
        assertFalse(viewModel.uiState.value.stability.isSettled)

        // The second scan reads everything 4 dB weaker and misses the cafe; the third agrees with the first.
        scanRepository.recordScan(networks.filterNot { it.ssid == "Cafe" }.map { it.copy(rssiDbm = it.rssiDbm - 4) }, timeMillis = 41_000L)
        scanRepository.recordScan(networks, timeMillis = 81_000L)

        with(viewModel.uiState.value) {
            assertEquals(ScanStability(scanCount = 3), stability)
            assertTrue(stability.isSettled)
            assertEquals(-41, report.networks.single().group.strongestRssiDbm)
            assertEquals(-61, bandNetworks.getValue(WifiBand.GHZ_2_4).first { it.bssid == "n1" }.rssiDbm)
            assertEquals(listOf("Neighbour", "Cafe"), candidates.map { it.group.name })
        }
    }

    @Test
    fun `walking away starts measuring again`() = runTest {
        ownedRepository.ownedNetworks.value = ownedSsids("Home")
        collectInBackground(viewModel.uiState)
        scanRepository.emitNetworks(networks)
        scanRepository.recordScan(networks, timeMillis = 41_000L)
        scanRepository.recordScan(networks, timeMillis = 81_000L)
        assertTrue(viewModel.uiState.value.stability.isSettled)

        scanRepository.recordScan(networks.map { it.copy(rssiDbm = it.rssiDbm - 20) }, timeMillis = 121_000L)

        with(viewModel.uiState.value) {
            assertEquals(ScanStability(scanCount = 1, hasMoved = true), stability)
            assertEquals(-60, report.networks.single().group.strongestRssiDbm)
        }
    }

    @Test
    fun `scans periodically only while started`() = runTest {
        viewModel.onStart()
        viewModel.onStart()
        assertEquals(2, scanRepository.scanRequests)

        advanceTimeBy(ObservePeriodicScanUseCase.DEFAULT_INTERVAL_MILLIS + 1)
        assertEquals(3, scanRepository.scanRequests)

        viewModel.onStop()
        advanceTimeBy(ObservePeriodicScanUseCase.DEFAULT_INTERVAL_MILLIS * 3)
        assertEquals(3, scanRepository.scanRequests)
    }
}
