package com.neteinstein.wifidoctor.feature.tracker

import com.neteinstein.wifidoctor.core.domain.time.TimeProvider
import com.neteinstein.wifidoctor.core.domain.usecase.ObserveConnectedNetworkUseCase
import com.neteinstein.wifidoctor.core.domain.usecase.ObserveScanStateUseCase
import com.neteinstein.wifidoctor.core.domain.usecase.ObserveTrackerScansUseCase
import com.neteinstein.wifidoctor.core.domain.usecase.RequestScanUseCase
import com.neteinstein.wifidoctor.core.domain.usecase.TrackSignalUseCase
import com.neteinstein.wifidoctor.core.model.TrackingMode
import com.neteinstein.wifidoctor.core.testing.FakeConnectionRepository
import com.neteinstein.wifidoctor.core.testing.FakeWifiScanRepository
import com.neteinstein.wifidoctor.core.testing.MainDispatcherRule
import com.neteinstein.wifidoctor.core.testing.collectInBackground
import com.neteinstein.wifidoctor.core.testing.testConnectedNetwork
import com.neteinstein.wifidoctor.core.testing.testNetwork
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SignalTrackerViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val scanRepository = FakeWifiScanRepository()
    private val connectionRepository = FakeConnectionRepository()
    private val weak = testNetwork(bssid = "aa", ssid = "Far", rssiDbm = -80, lastSeenMillis = 10)
    private val strong = testNetwork(bssid = "bb", ssid = "Near", rssiDbm = -45, lastSeenMillis = 10)
    private val connected = testNetwork(bssid = "cc", ssid = "Mine", rssiDbm = -60, lastSeenMillis = 10)

    private fun TestScope.viewModel(bssid: String? = null) = SignalTrackerViewModel(
        initialBssid = bssid,
        observeScanState = ObserveScanStateUseCase(scanRepository),
        observeConnectedNetwork = ObserveConnectedNetworkUseCase(connectionRepository),
        trackSignal = TrackSignalUseCase(scanRepository, connectionRepository, TimeProvider { currentTime }),
        observeTrackerScans = ObserveTrackerScansUseCase(scanRepository, connectionRepository),
        requestScan = RequestScanUseCase(scanRepository),
    ).also { collectInBackground(it.uiState) }

    @Test
    fun `without an access point it lists them, the connected one first, then strongest first`() = runTest {
        val viewModel = viewModel()
        assertIs<SignalTrackerUiState.Picking>(viewModel.uiState.value).also { assertEquals(true, it.isLoading) }

        scanRepository.emitNetworks(listOf(weak, strong, connected))
        connectionRepository.connectedNetwork.value = testConnectedNetwork(bssid = "CC")
        with(assertIs<SignalTrackerUiState.Picking>(viewModel.uiState.value)) {
            assertEquals(listOf("cc", "bb", "aa"), networks.map { it.bssid })
            assertEquals("CC", connectedBssid)
            assertFalse(isLoading)
        }

        viewModel.onStart()
        runCurrent()
        assertEquals(1, scanRepository.scanRequests)
    }

    @Test
    fun `picking one tracks it and keeps scans coming while visible`() = runTest {
        scanRepository.emitNetworks(listOf(weak, strong))
        val viewModel = viewModel()
        viewModel.onStart()
        runCurrent()

        viewModel.selectAccessPoint("bb")
        runCurrent()
        with(assertIs<SignalTrackerUiState.Tracking>(viewModel.uiState.value)) {
            assertEquals("bb", track.bssid)
            assertEquals(listOf(-45), track.readings.map { it.rssiDbm })
            assertEquals(TrackingMode.THROTTLED_SCANS, mode)
        }
        val requests = scanRepository.scanRequests
        advanceTimeBy(TrackingMode.THROTTLED_SCANS.scanIntervalMillis!! + 1)
        assertEquals(requests + 1, scanRepository.scanRequests)

        viewModel.onStop()
        advanceTimeBy(TrackingMode.THROTTLED_SCANS.scanIntervalMillis!! * 4)
        assertEquals(requests + 1, scanRepository.scanRequests)

        viewModel.changeAccessPoint()
        assertIs<SignalTrackerUiState.Picking>(viewModel.uiState.value)
    }

    @Test
    fun `opened from a network it tracks that one straight away`() = runTest {
        scanRepository.emitNetworks(listOf(weak, strong))
        val viewModel = viewModel(bssid = "aa")

        with(assertIs<SignalTrackerUiState.Tracking>(viewModel.uiState.value)) {
            assertEquals("Far", track.ssid)
            assertNull(mode, "no scans until the screen is visible")
        }
    }

    @Test
    fun `reports when Wi-Fi is turned off`() = runTest {
        val viewModel = viewModel(bssid = "aa")
        scanRepository.scanState.value = scanRepository.scanState.value.copy(isWifiEnabled = false)

        assertFalse(assertIs<SignalTrackerUiState.Tracking>(viewModel.uiState.value).isWifiEnabled)
    }
}
