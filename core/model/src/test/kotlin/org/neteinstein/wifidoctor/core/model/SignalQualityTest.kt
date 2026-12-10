package org.neteinstein.wifidoctor.core.model

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test

class SignalQualityTest {
    @Test
    fun `noise floor grows about 3 dB per doubling of the channel width`() {
        assertEquals(-94, NoiseFloor.estimateDbm(ChannelWidth.MHZ_20))
        assertEquals(-91, NoiseFloor.estimateDbm(ChannelWidth.MHZ_40))
        assertEquals(-88, NoiseFloor.estimateDbm(ChannelWidth.MHZ_80))
        assertEquals(-85, NoiseFloor.estimateDbm(ChannelWidth.MHZ_160))
        assertEquals(-85, NoiseFloor.estimateDbm(ChannelWidth.MHZ_80_PLUS_80))
        assertEquals(-82, NoiseFloor.estimateDbm(ChannelWidth.MHZ_320))
    }

    @Test
    fun `readiness needs both the signal and the SNR, with a margin before not ready`() {
        val calls = WifiActivity.CALLS_AND_VIDEO
        assertEquals(Readiness.READY, ActivityReadiness.of(calls, rssiDbm = -67, snrDb = 25).readiness)
        assertEquals(Readiness.MARGINAL, ActivityReadiness.of(calls, rssiDbm = -70, snrDb = 30).readiness)
        assertEquals(Readiness.MARGINAL, ActivityReadiness.of(calls, rssiDbm = -60, snrDb = 20).readiness)
        assertEquals(Readiness.NOT_READY, ActivityReadiness.of(calls, rssiDbm = -73, snrDb = 30).readiness)
        assertEquals(Readiness.NOT_READY, ActivityReadiness.of(calls, rssiDbm = -50, snrDb = 19).readiness)
    }

    @Test
    fun `an assessment derives the SNR, strength and neighbour margin`() {
        val assessment = SignalAssessment(
            rssiDbm = -60,
            noiseFloorDbm = -94,
            readiness = WifiActivity.entries.map { ActivityReadiness.of(it, -60, 34) },
            insights = emptyList(),
            strongestNeighbourDbm = -72,
        )
        assertEquals(34, assessment.snrDb)
        assertEquals(SignalStrength.GOOD, assessment.strength)
        assertEquals(12, assessment.neighbourMarginDb)
        assertEquals(Readiness.READY, assessment.readinessFor(WifiActivity.CALLS_AND_VIDEO))
        assertNull(assessment.copy(strongestNeighbourDbm = null).neighbourMarginDb)
    }

    @Test
    fun `the meter summarises its samples`() {
        val meter = SignalMeter(
            connected = ConnectedNetwork(null, null, 2437, WifiBand.GHZ_2_4, 6, -60, null, WifiStandard.WIFI_6),
            network = null,
            assessment = SignalAssessment(-60, -94, emptyList(), emptyList()),
            samples = listOf(-60, -64, -56, -60).mapIndexed { index, rssi -> SignalSample(index * 1_000L, rssi, rssi + 94) },
        )
        assertEquals(-64, meter.minDbm)
        assertEquals(-56, meter.maxDbm)
        assertEquals(-60, meter.averageDbm)
        assertEquals(2.83f, meter.stabilityDb!!, 0.01f)

        val empty = meter.copy(samples = emptyList())
        assertNull(empty.minDbm)
        assertNull(empty.averageDbm)
        assertNull(empty.stabilityDb)
    }

    @Test
    fun `standard deviation needs two values`() {
        assertNull(listOf(1f).standardDeviation())
        assertEquals(0f, listOf(3f, 3f).standardDeviation())
        assertEquals(1f, listOf(1f, 3f).standardDeviation())
    }

    @Test
    fun `beacon info flags transition mode, legacy ciphers and slow basic rates`() {
        val wpa3Transition = BeaconInfo(authKeyManagement = setOf(AuthKeyManagement.SAE, AuthKeyManagement.PSK))
        assertTrue(wpa3Transition.isTransitionMode)
        assertFalse(BeaconInfo(authKeyManagement = setOf(AuthKeyManagement.SAE)).isTransitionMode)
        assertTrue(BeaconInfo(pairwiseCiphers = setOf(Cipher.CCMP, Cipher.TKIP)).usesLegacyCipher)
        assertFalse(BeaconInfo(pairwiseCiphers = setOf(Cipher.CCMP)).usesLegacyCipher)
        assertEquals(1f, BeaconInfo(basicRatesMbps = listOf(2f, 1f, 5.5f)).lowestBasicRateMbps)
        assertNull(BeaconInfo().lowestBasicRateMbps)
        assertEquals(3, BeaconElement(11, null, ElementKind.BSS_LOAD, "0a00ff").length)
    }
}
