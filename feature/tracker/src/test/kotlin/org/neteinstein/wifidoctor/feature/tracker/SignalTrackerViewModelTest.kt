package org.neteinstein.wifidoctor.feature.tracker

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
import org.neteinstein.wifidoctor.core.domain.time.TimeProvider
import org.neteinstein.wifidoctor.core.domain.usecase.GetBluetoothStatusUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.ObserveBluetoothDevicesUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.ObserveConnectedNetworkUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.ObserveRangingUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.ObserveScanStateUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.ObserveTrackerScansUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.RequestScanUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.TrackBluetoothDeviceUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.TrackSignalUseCase
import org.neteinstein.wifidoctor.core.model.BluetoothSighting
import org.neteinstein.wifidoctor.core.model.BluetoothStatus
import org.neteinstein.wifidoctor.core.model.RangeMeasurement
import org.neteinstein.wifidoctor.core.model.RangingState
import org.neteinstein.wifidoctor.core.model.TrackingMode
import org.neteinstein.wifidoctor.core.testing.FakeBluetoothRepository
import org.neteinstein.wifidoctor.core.testing.FakeConnectionRepository
import org.neteinstein.wifidoctor.core.testing.FakeWifiRangingRepository
import org.neteinstein.wifidoctor.core.testing.FakeWifiScanRepository
import org.neteinstein.wifidoctor.core.testing.MainDispatcherRule
import org.neteinstein.wifidoctor.core.testing.collectInBackground
import org.neteinstein.wifidoctor.core.testing.testConnectedNetwork
import org.neteinstein.wifidoctor.core.testing.testNetwork

@OptIn(ExperimentalCoroutinesApi::class)
class SignalTrackerViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val scanRepository = FakeWifiScanRepository()
    private val connectionRepository = FakeConnectionRepository()
    private val rangingRepository = FakeWifiRangingRepository(permission = false, measurements = listOf(RangeMeasurement(4.2, 0.5, 0)))
    private val bluetoothRepository = FakeBluetoothRepository(status = BluetoothStatus.NEEDS_PERMISSION)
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
        observeRanging = ObserveRangingUseCase(rangingRepository),
        getBluetoothStatus = GetBluetoothStatusUseCase(bluetoothRepository),
        observeBluetoothDevices = ObserveBluetoothDevicesUseCase(bluetoothRepository, TimeProvider { currentTime }),
        trackBluetoothDevice = TrackBluetoothDeviceUseCase(bluetoothRepository, TimeProvider { currentTime }),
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

        viewModel.changeTarget()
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

    @Test
    fun `an access point that can measure distances shows them once Nearby devices is allowed`() = runTest {
        scanRepository.emitNetworks(listOf(strong.copy(supportsRtt = true)))
        val viewModel = viewModel(bssid = "bb")
        runCurrent()
        assertEquals(RangingState.NeedsPermission, assertIs<SignalTrackerUiState.Tracking>(viewModel.uiState.value).ranging)

        rangingRepository.permission = true
        viewModel.onPermissionResult()
        runCurrent()
        val ranging = assertIs<RangingState.Measuring>(assertIs<SignalTrackerUiState.Tracking>(viewModel.uiState.value).ranging)
        assertEquals(4.2, ranging.latest?.distanceMeters)
        // It keeps measuring even when a later scan misses the access point.
        scanRepository.emitNetworks(emptyList())
        advanceTimeBy(1_001)
        assertIs<RangingState.Measuring>(assertIs<SignalTrackerUiState.Tracking>(viewModel.uiState.value).ranging)
    }

    @Test
    fun `access points that cannot measure distances are never ranged`() = runTest {
        scanRepository.emitNetworks(listOf(strong))
        rangingRepository.permission = true
        val viewModel = viewModel(bssid = "bb")
        runCurrent()

        assertEquals(RangingState.Unsupported, assertIs<SignalTrackerUiState.Tracking>(viewModel.uiState.value).ranging)
        assertEquals(emptyList(), rangingRepository.ranged)
    }

    @Test
    fun `the Bluetooth tab asks for permission, then lists and tracks devices`() = runTest {
        val viewModel = viewModel()
        viewModel.onStart()
        viewModel.selectTab(TrackerTab.BLUETOOTH)
        runCurrent()
        with(assertIs<SignalTrackerUiState.Picking>(viewModel.uiState.value)) {
            assertEquals(TrackerTab.BLUETOOTH, tab)
            assertEquals(BluetoothStatus.NEEDS_PERMISSION, bluetoothStatus)
            assertFalse(isLoading)
        }

        bluetoothRepository.status = BluetoothStatus.READY
        viewModel.onPermissionResult()
        runCurrent()
        assertEquals(true, assertIs<SignalTrackerUiState.Picking>(viewModel.uiState.value).isLoading)
        bluetoothRepository.sightings.emit(BluetoothSighting("AA:01", "Buds", -60, currentTime, "Samsung"))
        advanceTimeBy(1_001)
        assertEquals(listOf("Buds"), assertIs<SignalTrackerUiState.Picking>(viewModel.uiState.value).bluetoothDevices.map { it.name })

        viewModel.selectBluetoothDevice("AA:01")
        runCurrent()
        bluetoothRepository.sightings.emit(BluetoothSighting("AA:01", null, -58, currentTime))
        advanceTimeBy(1_001)
        with(assertIs<SignalTrackerUiState.TrackingBluetooth>(viewModel.uiState.value)) {
            assertEquals(listOf(-58), track.readings.map { it.rssiDbm })
            assertEquals(BluetoothStatus.READY, bluetoothStatus)
        }

        // Bluetooth switched off while away from the screen.
        bluetoothRepository.status = BluetoothStatus.OFF
        viewModel.onStop()
        viewModel.onStart()
        runCurrent()
        with(assertIs<SignalTrackerUiState.TrackingBluetooth>(viewModel.uiState.value)) {
            assertEquals(BluetoothStatus.OFF, bluetoothStatus)
            assertFalse(track.isInRange)
        }
        assertEquals(1, scanRepository.scanRequests, "Bluetooth needs no Wi-Fi scans")
    }
}
