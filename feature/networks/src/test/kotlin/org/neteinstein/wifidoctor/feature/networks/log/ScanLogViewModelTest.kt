package org.neteinstein.wifidoctor.feature.networks.log

import app.cash.turbine.test
import kotlin.test.assertEquals
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.neteinstein.wifidoctor.core.domain.usecase.ObserveScanLogUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.RequestScanUseCase
import org.neteinstein.wifidoctor.core.model.ScanRequestResult
import org.neteinstein.wifidoctor.core.testing.FakeWifiScanRepository
import org.neteinstein.wifidoctor.core.testing.MainDispatcherRule
import org.neteinstein.wifidoctor.core.testing.collectInBackground
import org.neteinstein.wifidoctor.core.testing.testNetwork

class ScanLogViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val scanRepository = FakeWifiScanRepository()

    private fun viewModel() = ScanLogViewModel(ObserveScanLogUseCase(scanRepository), RequestScanUseCase(scanRepository))

    @Test
    fun `logs each scan newest first with what changed`() = runTest {
        val viewModel = viewModel()
        collectInBackground(viewModel.uiState)
        assertEquals(ScanLogUiState(), viewModel.uiState.value)

        scanRepository.emitNetworks(listOf(testNetwork(bssid = "a", rssiDbm = -60)), lastUpdatedMillis = 1_000)
        scanRepository.emitNetworks(listOf(testNetwork(bssid = "a", rssiDbm = -50), testNetwork(bssid = "b")), lastUpdatedMillis = 2_000)

        val (newest, first) = viewModel.uiState.value.entries
        assertEquals(2_000, newest.timeMillis)
        assertEquals(listOf("b"), newest.appeared.map { it.bssid })
        assertEquals(listOf(10), newest.signalChanges.map { it.deltaDb })
        assertEquals(1_000, first.timeMillis)
    }

    @Test
    fun `scanning tells the user when Android throttles it`() = runTest {
        val viewModel = viewModel()
        viewModel.event.test {
            viewModel.onScan()
            runCurrent()
            expectNoEvents()

            scanRepository.nextScanResult = ScanRequestResult.THROTTLED
            viewModel.onScan()
            assertEquals(ScanLogEvent.Throttled, awaitItem())
        }
        assertEquals(2, scanRepository.scanRequests)
    }
}
