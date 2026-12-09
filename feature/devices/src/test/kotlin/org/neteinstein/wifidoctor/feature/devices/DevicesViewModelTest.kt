package org.neteinstein.wifidoctor.feature.devices

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.neteinstein.wifidoctor.core.domain.time.TimeProvider
import org.neteinstein.wifidoctor.core.domain.usecase.ScanNetworkDevicesUseCase
import org.neteinstein.wifidoctor.core.model.DeviceScanStatus
import org.neteinstein.wifidoctor.core.testing.FakeNetworkDevicesRepository
import org.neteinstein.wifidoctor.core.testing.MainDispatcherRule
import org.neteinstein.wifidoctor.core.testing.collectInBackground

@OptIn(ExperimentalCoroutinesApi::class)
class DevicesViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeNetworkDevicesRepository(events = SampleDevices.events)

    private fun TestScope.viewModel() = DevicesViewModel(ScanNetworkDevicesUseCase(repository, TimeProvider { 0L }))
        .also { collectInBackground(it.uiState) }

    @Test
    fun `scans once shown, and again on request`() = runTest {
        val viewModel = DevicesViewModel(ScanNetworkDevicesUseCase(repository, TimeProvider { 0L }))
        assertNull(viewModel.uiState.value.scan)
        assertTrue(viewModel.uiState.value.isScanning)
        collectInBackground(viewModel.uiState)
        runCurrent()

        with(viewModel.uiState.value) {
            assertEquals(DeviceScanStatus.DONE, scan?.status)
            assertEquals(9, scan?.devices?.size)
            assertFalse(isScanning)
        }
        viewModel.onStart()
        runCurrent()
        assertEquals(1, repository.discoveries, "a finished scan is not repeated just for coming back")

        viewModel.rescan()
        runCurrent()
        assertEquals(2, repository.discoveries)
    }

    @Test
    fun `once local network access is allowed, coming back to the screen scans`() = runTest {
        repository.localNetworkAccess = false
        val viewModel = viewModel()
        runCurrent()
        assertEquals(DeviceScanStatus.NEEDS_LOCAL_NETWORK_ACCESS, viewModel.uiState.value.scan?.status)

        repository.localNetworkAccess = true
        viewModel.onStart()
        runCurrent()
        assertEquals(DeviceScanStatus.DONE, viewModel.uiState.value.scan?.status)
    }

    @Test
    fun `off Wi-Fi it says so, and looks again when the screen comes back`() = runTest {
        val subnet = repository.subnet
        repository.subnet = null
        val viewModel = viewModel()
        runCurrent()
        assertEquals(DeviceScanStatus.NOT_ON_WIFI, viewModel.uiState.value.scan?.status)

        repository.subnet = subnet
        viewModel.onStart()
        runCurrent()
        assertEquals(DeviceScanStatus.DONE, viewModel.uiState.value.scan?.status)
    }
}
