package org.neteinstein.wifidoctor.core.domain.usecase

import app.cash.turbine.test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.neteinstein.wifidoctor.core.domain.time.TimeProvider
import org.neteinstein.wifidoctor.core.model.ApplianceImpact
import org.neteinstein.wifidoctor.core.model.BeaconInfo
import org.neteinstein.wifidoctor.core.model.ChannelWidth
import org.neteinstein.wifidoctor.core.model.InterferenceClue
import org.neteinstein.wifidoctor.core.model.InterferenceSource
import org.neteinstein.wifidoctor.core.model.InterferenceVerdict
import org.neteinstein.wifidoctor.core.model.LinkSample
import org.neteinstein.wifidoctor.core.model.LinkSampling
import org.neteinstein.wifidoctor.core.model.SignalSample
import org.neteinstein.wifidoctor.core.model.WifiBand
import org.neteinstein.wifidoctor.core.testing.FakeConnectionRepository
import org.neteinstein.wifidoctor.core.testing.FakeWifiScanRepository
import org.neteinstein.wifidoctor.core.testing.testConnectedNetwork
import org.neteinstein.wifidoctor.core.testing.testNetwork

@OptIn(ExperimentalCoroutinesApi::class)
class SignalMeterAndInterferenceTest {
    private val scanRepository = FakeWifiScanRepository()
    private val connectionRepository = FakeConnectionRepository()

    private fun TestScope.meter() =
        ObserveSignalMeterUseCase(scanRepository, connectionRepository, TimeProvider { currentTime }, AssessSignalUseCase())

    @Test
    fun `the meter samples the connection every second and restarts on another access point`() = runTest {
        val home = testNetwork(rssiDbm = -55, width = ChannelWidth.MHZ_40)
        scanRepository.emitNetworks(listOf(home))
        connectionRepository.connectedNetwork.value = testConnectedNetwork(rssiDbm = -55).copy(rxLinkSpeedMbps = 300)

        meter()().test {
            with(awaitItem()!!) {
                assertEquals(home, network)
                assertEquals(listOf(SignalSample(0, -55, 36, 300)), samples)
            }
            connectionRepository.connectedNetwork.value = testConnectedNetwork(rssiDbm = -61).copy(rxLinkSpeedMbps = 300)
            // A new value between ticks updates the assessment but adds no sample.
            assertEquals(-61, awaitItem()!!.assessment.rssiDbm)
            advanceTimeBy(1_001)
            assertEquals(listOf(-55, -61), awaitItem()!!.samples.map { it.rssiDbm })

            connectionRepository.connectedNetwork.value = testConnectedNetwork(bssid = "other", rssiDbm = -70)
            with(awaitItem()!!) {
                assertNull(network)
                // A fresh history, starting with a reading right away.
                assertEquals(listOf(-70), samples.map { it.rssiDbm })
            }
            connectionRepository.connectedNetwork.value = null
            assertNull(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `sampling the link reports progress, then the sample with the access point's view of the channel`() = runTest {
        val beacon = BeaconInfo(stationCount = 3, channelUtilization = 0.6f)
        scanRepository.emitNetworks(listOf(testNetwork(rssiDbm = -50).copy(beacon = beacon), testNetwork(bssid = "next", rssiDbm = -80)))
        connectionRepository.connectedNetwork.value =
            testConnectedNetwork(rssiDbm = -50).copy(rxLinkSpeedMbps = 100, maxLinkSpeedMbps = 286)

        SampleLinkUseCase(meter(), scanRepository)(sampleCount = 3).test {
            assertEquals(LinkSampling.Running(0f, emptyList()), awaitItem())
            assertEquals(1, scanRepository.scanRequests)
            assertEquals(1, assertIs<LinkSampling.Running>(awaitItem()).samples.size)
            assertEquals(2f / 3, assertIs<LinkSampling.Running>(awaitItem()).progress)
            val sample = assertIs<LinkSampling.Done>(awaitItem()).sample
            assertEquals(3, sample.samples.size)
            assertEquals(WifiBand.GHZ_2_4, sample.band)
            assertEquals(0.6f, sample.channelUtilization)
            assertEquals(3, sample.stationCount)
            assertEquals(1, sample.coChannelNetworks)
            assertEquals(286, sample.expectedLinkSpeedMbps)
            awaitComplete()
        }
    }

    @Test
    fun `sampling gives up when not connected, or when the connection drops`() = runTest {
        SampleLinkUseCase(meter(), scanRepository)().test {
            awaitItem()
            assertEquals(LinkSampling.NotConnected, awaitItem())
            awaitComplete()
        }

        connectionRepository.connectedNetwork.value = testConnectedNetwork()
        SampleLinkUseCase(meter(), scanRepository)().test {
            awaitItem()
            assertIs<LinkSampling.Running>(awaitItem())
            connectionRepository.connectedNetwork.value = null
            assertEquals(LinkSampling.NotConnected, awaitItem())
            awaitComplete()
        }
    }

    private fun sample(
        rssi: List<Int> = List(10) { -55 },
        linkSpeed: Int = 400,
        utilization: Float? = 0.2f,
        stations: Int? = 2,
        coChannel: Int = 1,
        expected: Int? = 400,
    ) = LinkSample(
        samples = rssi.mapIndexed { index, value -> SignalSample(index.toLong(), value, value + 94, linkSpeed) },
        band = WifiBand.GHZ_2_4,
        channelUtilization = utilization,
        stationCount = stations,
        coChannelNetworks = coChannel,
        expectedLinkSpeedMbps = expected,
    )

    @Test
    fun `a quiet channel and a healthy link show no interference`() {
        val report = AnalyzeInterferenceUseCase()(sample())
        assertEquals(InterferenceVerdict.NONE_DETECTED, report.verdict)
        assertEquals(emptyList(), report.clues)
        assertTrue(InterferenceSource.MICROWAVE_OVEN in report.suspects)
    }

    @Test
    fun `a busy channel with few networks and a slow strong link is likely interference`() {
        val report = AnalyzeInterferenceUseCase()(sample(linkSpeed = 60, utilization = 0.75f))
        assertEquals(InterferenceVerdict.LIKELY, report.verdict)
        assertEquals(listOf(InterferenceClue.BusyChannel(0.75f, 1), InterferenceClue.SlowLink(60, 400)), report.clues)
    }

    @Test
    fun `wobble and dips alone make interference possible, with a slow link likely`() {
        val dips = listOf(-50, -50, -62, -50, -50, -63, -50, -50)
        val report = AnalyzeInterferenceUseCase()(sample(rssi = dips))
        assertEquals(InterferenceVerdict.POSSIBLE, report.verdict)
        assertTrue(report.clues.any { it is InterferenceClue.UnstableSignal })
        assertEquals(InterferenceClue.SignalDrops(2), report.clues.last())

        assertEquals(InterferenceVerdict.LIKELY, AnalyzeInterferenceUseCase()(sample(rssi = dips, linkSpeed = 100)).verdict)
    }

    @Test
    fun `busy time and slowness explained by Wi-Fi or a weak signal are not blamed on interference`() {
        val analyze = AnalyzeInterferenceUseCase()
        assertEquals(InterferenceVerdict.NONE_DETECTED, analyze(sample(utilization = 0.8f, coChannel = 6)).verdict)
        assertEquals(InterferenceVerdict.NONE_DETECTED, analyze(sample(utilization = 0.8f, stations = 20)).verdict)
        assertEquals(InterferenceVerdict.NONE_DETECTED, analyze(sample(rssi = List(5) { -78 }, linkSpeed = 20)).verdict)
        assertEquals(InterferenceVerdict.NONE_DETECTED, analyze(sample(utilization = null, linkSpeed = 20, expected = null)).verdict)
    }

    @Test
    fun `the appliance test compares speed, busy time and wobble`() {
        val compare = CompareApplianceTestUseCase()
        val baseline = sample()
        with(compare(baseline, sample(linkSpeed = 380, utilization = 0.22f))) {
            assertEquals(ApplianceImpact.NONE, impact)
            assertEquals(-5, linkSpeedChangePercent)
            assertEquals(2, utilizationChangePoints)
            assertEquals(0f, stabilityChangeDb)
        }
        assertEquals(ApplianceImpact.SOME, compare(baseline, sample(linkSpeed = 300)).impact)
        assertEquals(ApplianceImpact.SOME, compare(baseline, sample(utilization = 0.35f)).impact)
        assertEquals(ApplianceImpact.SOME, compare(baseline, sample(rssi = listOf(-50, -55, -60, -55, -50))).impact)
        assertEquals(ApplianceImpact.STRONG, compare(baseline, sample(linkSpeed = 150)).impact)
        assertEquals(ApplianceImpact.STRONG, compare(baseline, sample(utilization = 0.6f)).impact)
        val dips = List(6) { -55 } + listOf(-65, -66, -67)
        assertEquals(ApplianceImpact.STRONG, compare(baseline, sample(rssi = dips)).impact)

        with(compare(sample(utilization = null, linkSpeed = 0), sample(utilization = null))) {
            assertNull(linkSpeedChangePercent)
            assertNull(utilizationChangePoints)
        }
    }
}
