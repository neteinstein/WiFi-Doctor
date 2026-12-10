package org.neteinstein.wifidoctor.feature.signal

import org.junit.Test
import org.neteinstein.wifidoctor.core.domain.usecase.AnalyzeInterferenceUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.AssessSignalUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.CompareApplianceTestUseCase
import org.neteinstein.wifidoctor.core.model.LinkSample
import org.neteinstein.wifidoctor.core.model.SignalMeter
import org.neteinstein.wifidoctor.core.model.SignalSample
import org.neteinstein.wifidoctor.core.model.WifiBand
import org.neteinstein.wifidoctor.core.screenshottesting.SCREENSHOT_NOW_MILLIS
import org.neteinstein.wifidoctor.core.screenshottesting.SampleNetworks
import org.neteinstein.wifidoctor.core.screenshottesting.ScreenshotTest
import org.neteinstein.wifidoctor.core.testing.testConnectedNetwork

class SignalScreenshotTest : ScreenshotTest() {
    private fun samples(vararg dbm: Int, noiseFloorDbm: Int, linkSpeedMbps: (Int) -> Int? = { null }) = dbm.mapIndexed { index, rssi ->
        SignalSample(SCREENSHOT_NOW_MILLIS - (dbm.size - index) * 1_000L, rssi, rssi - noiseFloorDbm, linkSpeedMbps(index))
    }

    /** Walking away from the router on 5 GHz: fine next to it, marginal for calls two rooms away. */
    @Test
    fun meter() = snapshotLightAndDark("signal_meter") {
        val network = SampleNetworks.all.first { it.ssid == "Home 5G" }
        val connected = testConnectedNetwork(
            ssid = network.ssid,
            bssid = network.bssid,
            channel = network.channel,
            band = WifiBand.GHZ_5,
            rssiDbm = -66,
        ).copy(rxLinkSpeedMbps = 390, txLinkSpeedMbps = 432, maxLinkSpeedMbps = 1201)
        val assessment = AssessSignalUseCase()(connected.rssiDbm, network, SampleNetworks.all, connected)
        val walk = (0 until 90).map { second ->
            val base = if (second < 30) -48 else -48 - (second - 30) * 18 / 60
            base + listOf(0, 1, -1, 2, 0, -2, 1)[second % 7]
        }
        SignalMeterScreen(
            state = SignalMeterUiState.Measuring(
                SignalMeter(connected, network, assessment, samples(*walk.toIntArray(), noiseFloorDbm = assessment.noiseFloorDbm)),
            ),
            onBack = {},
        )
    }

    @Test
    fun notConnected() = snapshotLightAndDark("signal_not_connected") {
        SignalMeterScreen(state = SignalMeterUiState.NotConnected, onBack = {})
    }

    @Test
    fun interferenceReady() = snapshotLightAndDark("interference_ready") {
        InterferenceScreen(state = InterferenceUiState(), onBack = {})
    }

    /** A busy 2.4 GHz channel with few neighbours, a slow, jumpy link, then a microwave that makes it worse. */
    @Test
    fun interferenceResult() = snapshotLightAndDark("interference_result") {
        val readings = intArrayOf(-52, -53, -51, -60, -52, -50, -54, -51, -62, -52, -53, -51, -52, -61, -50, -52, -53, -51, -52, -53)
        val baseline = LinkSample(
            samples = samples(*readings, noiseFloorDbm = -94) { 72 },
            band = WifiBand.GHZ_2_4,
            channelUtilization = 0.74f,
            stationCount = 3,
            coChannelNetworks = 1,
            expectedLinkSpeedMbps = 229,
        )
        val withMicrowave = baseline.copy(
            samples = samples(*readings, noiseFloorDbm = -94) { 26 },
            channelUtilization = 0.93f,
        )
        val report = AnalyzeInterferenceUseCase()(baseline)
        InterferenceScreen(
            state = InterferenceUiState(
                stage = InterferenceStage.RESULT,
                report = report,
                comparison = CompareApplianceTestUseCase()(baseline, withMicrowave),
            ),
            onBack = {},
        )
    }

    @Test
    fun interferenceChecking() = snapshotLightAndDark("interference_checking") {
        val readings = intArrayOf(-55, -56, -54, -55, -57, -55, -54, -56, -55, -55)
        InterferenceScreen(
            state = InterferenceUiState(
                stage = InterferenceStage.CHECKING,
                progress = 0.5f,
                samples = samples(*readings, noiseFloorDbm = -94),
            ),
            onBack = {},
        )
    }
}
