package org.neteinstein.wifidoctor.feature.signal

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.neteinstein.wifidoctor.core.domain.time.TimeProvider
import org.neteinstein.wifidoctor.core.domain.usecase.AnalyzeInterferenceUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.AssessSignalUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.CompareApplianceTestUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.ObserveSignalMeterUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.RequestScanUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.SampleLinkUseCase
import org.neteinstein.wifidoctor.core.model.ApplianceImpact
import org.neteinstein.wifidoctor.core.model.InterferenceVerdict
import org.neteinstein.wifidoctor.core.testing.FakeConnectionRepository
import org.neteinstein.wifidoctor.core.testing.FakeWifiScanRepository
import org.neteinstein.wifidoctor.core.testing.MainDispatcherRule
import org.neteinstein.wifidoctor.core.testing.collectInBackground
import org.neteinstein.wifidoctor.core.testing.testConnectedNetwork
import org.neteinstein.wifidoctor.core.testing.testNetwork

@OptIn(ExperimentalCoroutinesApi::class)
class SignalViewModelsTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val scanRepository = FakeWifiScanRepository()
    private val connectionRepository = FakeConnectionRepository()

    private fun TestScope.meter() =
        ObserveSignalMeterUseCase(scanRepository, connectionRepository, TimeProvider { currentTime }, AssessSignalUseCase())

    private fun TestScope.signalMeterViewModel() =
        SignalMeterViewModel(meter(), RequestScanUseCase(scanRepository)).also { collectInBackground(it.uiState) }

    private fun TestScope.interferenceViewModel() = InterferenceViewModel(
        sampleLink = SampleLinkUseCase(meter(), scanRepository),
        analyzeInterference = AnalyzeInterferenceUseCase(),
        compareApplianceTest = CompareApplianceTestUseCase(),
    ).also { collectInBackground(it.uiState) }

    private fun connect(rssiDbm: Int = -55, rxLinkSpeedMbps: Int = 400) {
        scanRepository.emitNetworks(listOf(testNetwork(rssiDbm = rssiDbm)))
        connectionRepository.connectedNetwork.value = testConnectedNetwork(rssiDbm = rssiDbm).copy(rxLinkSpeedMbps = rxLinkSpeedMbps)
    }

    @Test
    fun `the meter measures the connection and says so only after a grace period when there is none`() = runTest {
        val viewModel = signalMeterViewModel()
        // Not connected yet: keeps loading for a moment, as Android reports the connection late.
        advanceTimeBy(1_000)
        assertEquals(SignalMeterUiState.Loading, viewModel.uiState.value)
        advanceTimeBy(600)
        assertEquals(SignalMeterUiState.NotConnected, viewModel.uiState.value)

        connect(rssiDbm = -58)
        with(assertIs<SignalMeterUiState.Measuring>(viewModel.uiState.value).meter) {
            assertEquals(-58, assessment.rssiDbm)
            assertEquals(1, samples.size)
        }
        advanceTimeBy(2_001)
        assertEquals(3, assertIs<SignalMeterUiState.Measuring>(viewModel.uiState.value).meter.samples.size)
    }

    @Test
    fun `starting the meter asks for a scan`() = runTest {
        val viewModel = signalMeterViewModel()
        viewModel.onStart()
        runCurrent()
        assertEquals(1, scanRepository.scanRequests)
    }

    @Test
    fun `the interference check samples the link, keeps its report, then compares an appliance test`() = runTest {
        connect()
        val viewModel = interferenceViewModel()
        assertEquals(InterferenceUiState(), viewModel.uiState.value)
        // Nothing to compare with before a check.
        viewModel.testAppliance()
        assertEquals(InterferenceStage.READY, viewModel.uiState.value.stage)

        viewModel.start()
        runCurrent()
        with(viewModel.uiState.value) {
            assertEquals(InterferenceStage.CHECKING, stage)
            assertEquals(1, samples.size)
        }
        advanceTimeBy(10_000)
        assertEquals(0.5f, viewModel.uiState.value.progress)
        advanceTimeBy(10_000)
        val report = with(viewModel.uiState.value) {
            assertEquals(InterferenceStage.RESULT, stage)
            assertNull(comparison)
            assertEquals(InterferenceVerdict.NONE_DETECTED, report?.verdict)
            assertNotNull(report)
        }

        // A microwave on: the link slows down by half.
        connectionRepository.connectedNetwork.value = testConnectedNetwork(rssiDbm = -55).copy(rxLinkSpeedMbps = 200)
        viewModel.testAppliance()
        runCurrent()
        with(viewModel.uiState.value) {
            assertEquals(InterferenceStage.RESULT, stage)
            assertTrue(isTestingAppliance)
            assertEquals(report, this.report)
        }
        advanceTimeBy(20_000)
        with(viewModel.uiState.value) {
            assertFalse(isTestingAppliance)
            assertEquals(report, this.report)
            assertEquals(ApplianceImpact.STRONG, comparison?.impact)
            assertEquals(-50, comparison?.linkSpeedChangePercent)
        }
    }

    @Test
    fun `the interference check says when there is no connection to watch`() = runTest {
        val viewModel = interferenceViewModel()
        viewModel.start()
        advanceTimeBy(3_001)
        assertEquals(InterferenceStage.NOT_CONNECTED, viewModel.uiState.value.stage)
    }

    @Test
    fun `losing the connection during the appliance test shows it`() = runTest {
        connect()
        val viewModel = interferenceViewModel()
        viewModel.start()
        advanceTimeBy(20_000)
        viewModel.testAppliance()
        advanceTimeBy(5_000)
        connectionRepository.connectedNetwork.value = null
        runCurrent()
        assertEquals(InterferenceStage.NOT_CONNECTED, viewModel.uiState.value.stage)
    }
}
