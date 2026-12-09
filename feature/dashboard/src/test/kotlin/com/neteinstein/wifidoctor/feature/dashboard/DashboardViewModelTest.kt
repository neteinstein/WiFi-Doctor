package com.neteinstein.wifidoctor.feature.dashboard

import app.cash.turbine.test
import com.neteinstein.wifidoctor.core.domain.usecase.CalculateBandOccupancyUseCase
import com.neteinstein.wifidoctor.core.domain.usecase.GetChannelAdviceUseCase
import com.neteinstein.wifidoctor.core.domain.usecase.ObserveConnectedNetworkUseCase
import com.neteinstein.wifidoctor.core.domain.usecase.ObservePeriodicScanUseCase
import com.neteinstein.wifidoctor.core.domain.usecase.ObserveScanStateUseCase
import com.neteinstein.wifidoctor.core.domain.usecase.RequestScanUseCase
import com.neteinstein.wifidoctor.core.model.ScanRequestResult
import com.neteinstein.wifidoctor.core.model.UserPreferences
import com.neteinstein.wifidoctor.core.model.WifiBand
import com.neteinstein.wifidoctor.core.testing.FakeConnectionRepository
import com.neteinstein.wifidoctor.core.testing.FakeUserPreferencesRepository
import com.neteinstein.wifidoctor.core.testing.FakeWifiScanRepository
import com.neteinstein.wifidoctor.core.testing.MainDispatcherRule
import com.neteinstein.wifidoctor.core.testing.collectInBackground
import com.neteinstein.wifidoctor.core.testing.testConnectedNetwork
import com.neteinstein.wifidoctor.core.testing.testNetwork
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

@OptIn(ExperimentalCoroutinesApi::class)
class DashboardViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val scanRepository = FakeWifiScanRepository()
    private val connectionRepository = FakeConnectionRepository()
    private val preferencesRepository = FakeUserPreferencesRepository(UserPreferences(autoScanEnabled = true))
    private val calculate = CalculateBandOccupancyUseCase()

    private val viewModel by lazy {
        DashboardViewModel(
            observeScanState = ObserveScanStateUseCase(scanRepository),
            observeConnectedNetwork = ObserveConnectedNetworkUseCase(connectionRepository),
            calculateBandOccupancy = calculate,
            getChannelAdvice = GetChannelAdviceUseCase(calculate),
            requestScan = RequestScanUseCase(scanRepository),
            observePeriodicScan = ObservePeriodicScanUseCase(preferencesRepository, scanRepository),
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
        }
        assertEquals(4, scanRepository.scanRequests)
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
}
