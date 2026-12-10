package org.neteinstein.wifidoctor.feature.dashboard

import app.cash.turbine.test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.neteinstein.wifidoctor.core.domain.usecase.CalculateBandOccupancyUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.GetChannelAdviceUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.GetOptimizationReportUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.GetSteadyScanUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.ObserveConnectedNetworkUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.ObserveLatencyUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.ObserveOwnedNetworksUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.ObservePeriodicScanUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.ObserveScanStateUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.ObserveUserPreferencesUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.RequestScanUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.SetNetworkOwnedUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.SetPingPausedUseCase
import org.neteinstein.wifidoctor.core.model.NetworkKey
import org.neteinstein.wifidoctor.core.model.ScanRequestResult
import org.neteinstein.wifidoctor.core.model.ScanStability
import org.neteinstein.wifidoctor.core.model.UserPreferences
import org.neteinstein.wifidoctor.core.model.WifiBand
import org.neteinstein.wifidoctor.core.testing.FakeConnectionRepository
import org.neteinstein.wifidoctor.core.testing.FakeLatencyRepository
import org.neteinstein.wifidoctor.core.testing.FakeOwnedNetworksRepository
import org.neteinstein.wifidoctor.core.testing.FakeUserPreferencesRepository
import org.neteinstein.wifidoctor.core.testing.FakeWifiScanRepository
import org.neteinstein.wifidoctor.core.testing.MainDispatcherRule
import org.neteinstein.wifidoctor.core.testing.collectInBackground
import org.neteinstein.wifidoctor.core.testing.ownedSsids
import org.neteinstein.wifidoctor.core.testing.testConnectedNetwork
import org.neteinstein.wifidoctor.core.testing.testNetwork
import org.neteinstein.wifidoctor.core.ui.component.SpectrumLayer

@OptIn(ExperimentalCoroutinesApi::class)
class DashboardViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val scanRepository = FakeWifiScanRepository()
    private val connectionRepository = FakeConnectionRepository()
    private val preferencesRepository = FakeUserPreferencesRepository(UserPreferences(autoScanEnabled = true))
    private val ownedRepository = FakeOwnedNetworksRepository()
    private val latencyRepository = FakeLatencyRepository(
        mapOf("192.168.1.1" to listOf(3f, 5f), "10.0.0.1" to listOf(8f), ObserveLatencyUseCase.INTERNET_HOST to listOf(20f, null)),
    )
    private val calculate = CalculateBandOccupancyUseCase()

    private val viewModel by lazy {
        DashboardViewModel(
            observeScanState = ObserveScanStateUseCase(scanRepository),
            observeConnectedNetwork = ObserveConnectedNetworkUseCase(connectionRepository),
            getSteadyScan = GetSteadyScanUseCase(),
            calculateBandOccupancy = calculate,
            getChannelAdvice = GetChannelAdviceUseCase(calculate),
            requestScan = RequestScanUseCase(scanRepository),
            observePeriodicScan = ObservePeriodicScanUseCase(preferencesRepository, scanRepository),
            observeOwnedNetworks = ObserveOwnedNetworksUseCase(ownedRepository),
            getOptimizationReport = GetOptimizationReportUseCase(),
            setNetworkOwned = SetNetworkOwnedUseCase(ownedRepository),
            observeLatency = ObserveLatencyUseCase(latencyRepository),
            observeUserPreferences = ObserveUserPreferencesUseCase(preferencesRepository),
            setPingPaused = SetPingPausedUseCase(preferencesRepository),
        )
    }

    private fun TestScope.collectState() = collectInBackground(viewModel.uiState)

    @Test
    fun `is loading until the first scan results arrive`() = runTest {
        collectState()
        assertTrue(viewModel.uiState.value.isLoading)

        scanRepository.emitNetworks(listOf(testNetwork(bssid = "a"), testNetwork(bssid = "b", channel = 11)))

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertEquals(2, state.totalNetworks)
        assertEquals(WifiBand.entries, state.bands.map { it.band })
        assertEquals(2, state.selectedOccupancy.networkCount)
        assertEquals(1_000L, state.lastUpdatedMillis)
    }

    @Test
    fun `reads the scans averaged in one spot instead of the latest alone`() = runTest {
        collectState()
        val home = testNetwork(bssid = "a", rssiDbm = -50)
        val neighbour = testNetwork(bssid = "b", channel = 11, rssiDbm = -70)

        scanRepository.emitNetworks(listOf(home, neighbour))
        assertEquals(ScanStability(scanCount = 1), viewModel.uiState.value.scanStability)

        // The next scans read the home network a little weaker, and the last one misses the neighbour.
        scanRepository.recordScan(listOf(home.copy(rssiDbm = -54), neighbour), timeMillis = 41_000L)
        scanRepository.recordScan(listOf(home.copy(rssiDbm = -52)), timeMillis = 81_000L)

        val state = viewModel.uiState.value
        assertTrue(state.scanStability.isSettled)
        assertEquals(2, state.totalNetworks)
        assertEquals(-52, state.selectedOccupancy.networks.first { it.bssid == "a" }.rssiDbm)
        assertEquals(81_000L, state.lastUpdatedMillis)
    }

    @Test
    fun `selects the busiest supported band when not connected`() = runTest {
        collectState()
        scanRepository.emitNetworks(
            listOf(
                testNetwork(bssid = "a"),
                testNetwork(bssid = "b", band = WifiBand.GHZ_5, channel = 36),
                testNetwork(bssid = "c", band = WifiBand.GHZ_5, channel = 149),
            ),
        )
        assertEquals(WifiBand.GHZ_5, viewModel.uiState.value.selectedBand)

        scanRepository.scanState.value = scanRepository.scanState.value.copy(supportedBands = setOf(WifiBand.GHZ_2_4))
        assertEquals(WifiBand.GHZ_2_4, viewModel.uiState.value.selectedBand)
    }

    @Test
    fun `falls back to 2_4 GHz when nothing is supported`() = runTest {
        collectState()
        scanRepository.scanState.value = scanRepository.scanState.value.copy(supportedBands = emptySet())

        assertEquals(WifiBand.GHZ_2_4, viewModel.uiState.value.selectedBand)
        assertFalse(viewModel.uiState.value.isSelectedBandSupported)
    }

    @Test
    fun `follows the connected band until the user picks one`() = runTest {
        collectState()
        connectionRepository.connectedNetwork.value = testConnectedNetwork(band = WifiBand.GHZ_6, channel = 37)
        scanRepository.emitNetworks(listOf(testNetwork()))

        assertEquals(WifiBand.GHZ_6, viewModel.uiState.value.selectedBand)

        viewModel.selectBand(WifiBand.GHZ_2_4)

        assertEquals(WifiBand.GHZ_2_4, viewModel.uiState.value.selectedBand)
        assertEquals(1, viewModel.uiState.value.selectedOccupancy.networkCount)
    }

    @Test
    fun `suggests a quieter channel for the connected network`() = runTest {
        collectState()
        connectionRepository.connectedNetwork.value = testConnectedNetwork(bssid = "own", channel = 6)
        scanRepository.emitNetworks(
            listOf(
                testNetwork(bssid = "own", channel = 6),
                testNetwork(bssid = "n1", channel = 6, rssiDbm = -40),
                testNetwork(bssid = "n2", channel = 6, rssiDbm = -45),
                testNetwork(bssid = "n3", channel = 5, rssiDbm = -50),
            ),
        )

        val advice = assertNotNull(viewModel.uiState.value.channelAdvice)
        assertEquals(6, advice.currentChannel)
        assertNotNull(advice.suggestedChannel)
        assertEquals("Home", viewModel.uiState.value.connectedNetwork?.ssid)
    }

    @Test
    fun `manual refresh surfaces every failure`() = runTest {
        viewModel.messages.test {
            scanRepository.nextScanResult = ScanRequestResult.STARTED
            viewModel.refresh()
            expectNoEvents()

            scanRepository.nextScanResult = ScanRequestResult.THROTTLED
            viewModel.refresh()
            assertEquals(DashboardMessage.SCAN_THROTTLED, awaitItem())

            scanRepository.nextScanResult = ScanRequestResult.WIFI_DISABLED
            viewModel.refresh()
            assertEquals(DashboardMessage.WIFI_DISABLED, awaitItem())

            scanRepository.nextScanResult = ScanRequestResult.PERMISSION_DENIED
            viewModel.refresh()
            assertEquals(DashboardMessage.PERMISSION_MISSING, awaitItem())

            scanRepository.nextScanResult = ScanRequestResult.LOCATION_DISABLED
            viewModel.refresh()
            assertEquals(DashboardMessage.LOCATION_DISABLED, awaitItem())
        }
        assertEquals(5, scanRepository.scanRequests)
    }

    @Test
    fun `periodic scans run only while started and stay quiet about throttling`() = runTest {
        viewModel.messages.test {
            scanRepository.nextScanResult = ScanRequestResult.THROTTLED
            viewModel.onStart()
            assertEquals(1, scanRepository.scanRequests)

            advanceTimeBy(ObservePeriodicScanUseCase.DEFAULT_INTERVAL_MILLIS + 1)
            assertEquals(2, scanRepository.scanRequests)
            expectNoEvents()

            scanRepository.nextScanResult = ScanRequestResult.WIFI_DISABLED
            advanceTimeBy(ObservePeriodicScanUseCase.DEFAULT_INTERVAL_MILLIS)
            assertEquals(DashboardMessage.WIFI_DISABLED, awaitItem())

            viewModel.onStop()
            advanceTimeBy(ObservePeriodicScanUseCase.DEFAULT_INTERVAL_MILLIS * 3)
            assertEquals(3, scanRepository.scanRequests)
        }
    }

    @Test
    fun `restarting does not duplicate periodic scans`() = runTest {
        viewModel.onStart()
        viewModel.onStart()
        assertEquals(2, scanRepository.scanRequests)

        advanceTimeBy(ObservePeriodicScanUseCase.DEFAULT_INTERVAL_MILLIS + 1)
        assertEquals(3, scanRepository.scanRequests)
        viewModel.onStop()
        assertNull(viewModel.uiState.value.channelAdvice)
    }

    @Test
    fun `the spectrum shows every band with every layer until the user narrows it`() = runTest {
        collectState()
        scanRepository.emitNetworks(listOf(testNetwork()))

        assertNull(viewModel.uiState.value.spectrumFilter)
        assertEquals(SpectrumLayer.entries.toSet(), viewModel.uiState.value.spectrumOverlays.visible)
        assertEquals(WifiBand.entries.toSet(), viewModel.uiState.value.supportedBands)

        viewModel.selectBand(WifiBand.GHZ_5)
        assertEquals(WifiBand.GHZ_5, viewModel.uiState.value.spectrumFilter)
        assertEquals(WifiBand.GHZ_5, viewModel.uiState.value.selectedBand)

        viewModel.showAllBands()
        assertNull(viewModel.uiState.value.spectrumFilter)
        assertEquals(WifiBand.GHZ_5, viewModel.uiState.value.selectedBand)
    }

    @Test
    fun `layers toggle on and off`() = runTest {
        collectState()

        viewModel.toggleLayer(SpectrumLayer.CHANNEL_GUIDE)
        assertFalse(SpectrumLayer.CHANNEL_GUIDE in viewModel.uiState.value.spectrumOverlays.visible)
        assertTrue(SpectrumLayer.MY_NETWORKS in viewModel.uiState.value.spectrumOverlays.visible)

        viewModel.toggleLayer(SpectrumLayer.CHANNEL_GUIDE)
        assertTrue(SpectrumLayer.CHANNEL_GUIDE in viewModel.uiState.value.spectrumOverlays.visible)
    }

    @Test
    fun `offers the connected network to claim and reports on it once claimed`() = runTest {
        collectState()
        connectionRepository.connectedNetwork.value = testConnectedNetwork(bssid = "own", channel = 3)
        scanRepository.emitNetworks(
            listOf(
                testNetwork(bssid = "own", channel = 3),
                testNetwork(bssid = "n1", ssid = "Neighbour", channel = 1, rssiDbm = -45),
                testNetwork(bssid = "n2", ssid = "Neighbour 2", channel = 6, rssiDbm = -45),
            ),
        )

        val key = assertNotNull(viewModel.uiState.value.claimableConnectedKey)
        assertEquals(NetworkKey.Ssid("Home"), key)
        assertTrue(viewModel.uiState.value.report.networks.isEmpty())
        assertTrue(viewModel.uiState.value.spectrumOverlays.ownedBssids.isEmpty())

        viewModel.claimNetwork(key)

        val state = viewModel.uiState.value
        assertNull(state.claimableConnectedKey)
        assertEquals(setOf("own"), state.spectrumOverlays.ownedBssids)
        assertEquals(listOf("Home"), state.report.networks.map { it.group.name })
        assertTrue(state.report.tips.isNotEmpty())
        assertEquals(state.report.moves, state.spectrumOverlays.suggestedMoves)
    }

    @Test
    fun `best channels are marked for every band with networks`() = runTest {
        ownedRepository.ownedNetworks.value = ownedSsids("Home")
        collectState()
        scanRepository.emitNetworks(
            listOf(
                testNetwork(bssid = "a", channel = 1),
                testNetwork(bssid = "b", band = WifiBand.GHZ_5, channel = 36),
            ),
        )

        val best = viewModel.uiState.value.spectrumOverlays.bestChannels
        assertNotNull(best[WifiBand.GHZ_2_4])
        assertNotNull(best[WifiBand.GHZ_5])
    }

    @Test
    fun `pings the router and the internet only while connected`() = runTest {
        collectState()
        scanRepository.emitNetworks(listOf(testNetwork()))
        assertNull(viewModel.uiState.value.latency)
        assertTrue(latencyRepository.pinged.isEmpty())

        connectionRepository.connectedNetwork.value = testConnectedNetwork()
        with(assertNotNull(viewModel.uiState.value.latency)) {
            assertEquals("192.168.1.1", router?.host)
            assertEquals(listOf<Float?>(3f), router?.samples)
            assertEquals(listOf<Float?>(20f), internet.samples)
        }

        advanceTimeBy(ObserveLatencyUseCase.INTERVAL_MILLIS + 1)
        with(assertNotNull(viewModel.uiState.value.latency)) {
            assertEquals(listOf<Float?>(3f, 5f), router?.samples)
            assertEquals(listOf(20f, null), internet.samples)
        }

        connectionRepository.connectedNetwork.value = null
        assertNull(viewModel.uiState.value.latency)
        val probes = latencyRepository.pinged.size
        advanceTimeBy(ObserveLatencyUseCase.INTERVAL_MILLIS * 5)
        assertEquals(probes, latencyRepository.pinged.size)
    }

    @Test
    fun `starts over when the router changes but not when only the signal does`() = runTest {
        collectState()
        connectionRepository.connectedNetwork.value = testConnectedNetwork(rssiDbm = -50)
        advanceTimeBy(ObserveLatencyUseCase.INTERVAL_MILLIS + 1)
        assertEquals(2, viewModel.uiState.value.latency?.router?.samples?.size)

        connectionRepository.connectedNetwork.value = testConnectedNetwork(rssiDbm = -60)
        assertEquals(2, viewModel.uiState.value.latency?.router?.samples?.size)

        connectionRepository.connectedNetwork.value = testConnectedNetwork(gatewayAddress = "10.0.0.1")
        assertEquals(listOf<Float?>(8f), viewModel.uiState.value.latency?.router?.samples)

        connectionRepository.connectedNetwork.value = testConnectedNetwork(gatewayAddress = null)
        assertNull(viewModel.uiState.value.latency?.router)
    }

    @Test
    fun `pausing stops the ping, freezes the last measurement and is remembered`() = runTest {
        collectState()
        connectionRepository.connectedNetwork.value = testConnectedNetwork()
        advanceTimeBy(ObserveLatencyUseCase.INTERVAL_MILLIS + 1)
        val measured = assertNotNull(viewModel.uiState.value.latency)
        assertEquals(2, measured.router?.samples?.size)

        viewModel.setPingPaused(true)
        assertTrue(viewModel.uiState.value.isPingPaused)
        assertTrue(preferencesRepository.preferences.value.pingPaused)
        val probes = latencyRepository.pinged.size
        advanceTimeBy(ObserveLatencyUseCase.INTERVAL_MILLIS * 5)
        assertEquals(probes, latencyRepository.pinged.size)
        assertEquals(measured, viewModel.uiState.value.latency)

        // A frozen measurement of another router would be wrong: show an empty one instead.
        connectionRepository.connectedNetwork.value = testConnectedNetwork(gatewayAddress = "10.0.0.1")
        with(assertNotNull(viewModel.uiState.value.latency)) {
            assertEquals("10.0.0.1", router?.host)
            assertTrue(reports.all { it.samples.isEmpty() })
        }

        viewModel.setPingPaused(false)
        assertFalse(viewModel.uiState.value.isPingPaused)
        assertFalse(preferencesRepository.preferences.value.pingPaused)
        assertEquals(listOf<Float?>(8f), viewModel.uiState.value.latency?.router?.samples)
    }

    @Test
    fun `a ping paused before a restart stays paused, with nothing sent`() = runTest {
        preferencesRepository.preferences.value = UserPreferences(pingPaused = true)
        collectState()
        connectionRepository.connectedNetwork.value = testConnectedNetwork()
        advanceTimeBy(ObserveLatencyUseCase.INTERVAL_MILLIS * 3)

        assertTrue(latencyRepository.pinged.isEmpty())
        assertTrue(viewModel.uiState.value.isPingPaused)
        with(assertNotNull(viewModel.uiState.value.latency)) {
            assertEquals("192.168.1.1", router?.host)
            assertTrue(reports.all { it.samples.isEmpty() })
        }
    }
}
