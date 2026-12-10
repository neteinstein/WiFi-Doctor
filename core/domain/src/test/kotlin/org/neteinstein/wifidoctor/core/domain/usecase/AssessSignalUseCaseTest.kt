package org.neteinstein.wifidoctor.core.domain.usecase

import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test
import org.neteinstein.wifidoctor.core.model.ChannelWidth
import org.neteinstein.wifidoctor.core.model.Readiness
import org.neteinstein.wifidoctor.core.model.SignalInsight
import org.neteinstein.wifidoctor.core.model.WifiActivity
import org.neteinstein.wifidoctor.core.model.WifiBand
import org.neteinstein.wifidoctor.core.model.WifiStandard
import org.neteinstein.wifidoctor.core.testing.testConnectedNetwork
import org.neteinstein.wifidoctor.core.testing.testNetwork

class AssessSignalUseCaseTest {
    private val assess = AssessSignalUseCase()

    @Test
    fun `a strong clean signal is excellent for everything`() {
        val home = testNetwork(rssiDbm = -50)
        val assessment = assess(home.rssiDbm, home, listOf(home))

        assertEquals(-94, assessment.noiseFloorDbm)
        assertEquals(44, assessment.snrDb)
        assertTrue(WifiActivity.entries.all { assessment.readinessFor(it) == Readiness.READY })
        assertEquals(listOf<SignalInsight>(SignalInsight.Excellent), assessment.insights)
        assertNull(assessment.strongestNeighbourDbm)
        assertEquals(0, assessment.sharingNetworks)
    }

    @Test
    fun `below -67 dBm calls suffer, below -70 browsing does too`() {
        val home = testNetwork(rssiDbm = -69)
        assertEquals(listOf<SignalInsight>(SignalInsight.TooWeakForCalls(2)), assess(-69, home, listOf(home)).insights)
        assertEquals(Readiness.MARGINAL, assess(-69, home, listOf(home)).readinessFor(WifiActivity.CALLS_AND_VIDEO))

        val weak = assess(-78, home, listOf(home))
        assertEquals(listOf<SignalInsight>(SignalInsight.TooWeakForBrowsing(8)), weak.insights)
        assertEquals(Readiness.NOT_READY, weak.readinessFor(WifiActivity.BROWSING))
        assertEquals(Readiness.READY, weak.readinessFor(WifiActivity.BASIC))
    }

    @Test
    fun `a wide channel collects more noise, so a strong signal can still lack SNR`() {
        val wide = testNetwork(band = WifiBand.GHZ_6, channel = 37, width = ChannelWidth.MHZ_320, centerChannel = 63, rssiDbm = -60)
        val assessment = assess(wide.rssiDbm, wide, listOf(wide))
        assertEquals(22, assessment.snrDb)
        assertEquals(listOf<SignalInsight>(SignalInsight.LowSnr(22)), assessment.insights)
    }

    @Test
    fun `a neighbour within 10 dB on the same spectrum is called out`() {
        val home = testNetwork(bssid = "home", rssiDbm = -55)
        val neighbour = testNetwork(bssid = "next", ssid = "Next door", rssiDbm = -60)
        val elsewhere = testNetwork(bssid = "far", ssid = "Far", channel = 1, rssiDbm = -40)
        val assessment = assess(home.rssiDbm, home, listOf(home, neighbour, elsewhere))

        assertEquals(-60, assessment.strongestNeighbourDbm)
        assertEquals(1, assessment.sharingNetworks)
        assertEquals(listOf<SignalInsight>(SignalInsight.LoudNeighbour(neighbour, 5)), assessment.insights)
    }

    @Test
    fun `on 2_4 GHz it suggests the same network's faster band when it is strong enough`() {
        val home24 = testNetwork(bssid = "h24", rssiDbm = -50)
        val home5 = testNetwork(bssid = "h5", band = WifiBand.GHZ_5, channel = 36, rssiDbm = -62)
        val weak6 = testNetwork(bssid = "h6", band = WifiBand.GHZ_6, channel = 37, rssiDbm = -75)
        val insights = assess(home24.rssiDbm, home24, listOf(home24, home5, weak6)).insights
        assertEquals(listOf<SignalInsight>(SignalInsight.SwitchBand(WifiBand.GHZ_5, -62)), insights)

        // A hidden network cannot be matched by name.
        val hidden = testNetwork(bssid = "x", ssid = "", rssiDbm = -50)
        assertEquals(listOf<SignalInsight>(SignalInsight.Excellent), assess(-50, hidden, listOf(hidden, home5)).insights)
    }

    @Test
    fun `the connection's link speed is compared with what its signal allows`() {
        val connected = testConnectedNetwork(rssiDbm = -50).copy(rxLinkSpeedMbps = 72, maxLinkSpeedMbps = 286)
        val home = testNetwork(rssiDbm = -50)
        val assessment = assess(-50, home, listOf(home), connected)

        assertEquals(72, assessment.linkSpeedMbps)
        assertEquals(286, assessment.expectedLinkSpeedMbps)
        assertEquals(listOf<SignalInsight>(SignalInsight.SlowLink(72, 286)), assessment.insights)

        val healthy = assess(-50, home, listOf(home), connected.copy(rxLinkSpeedMbps = 258))
        assertEquals(listOf<SignalInsight>(SignalInsight.Excellent), healthy.insights)
    }

    @Test
    fun `without a scan result the connection's own channel is used for neighbours`() {
        val connected = testConnectedNetwork(bssid = "home", rssiDbm = -60).copy(linkSpeedMbps = 144)
        val neighbour = testNetwork(bssid = "next", rssiDbm = -65)
        val assessment = assess(-60, null, listOf(neighbour), connected)

        assertEquals(-65, assessment.strongestNeighbourDbm)
        assertEquals(144, assessment.linkSpeedMbps)
        assertNull(assessment.expectedLinkSpeedMbps)

        val unknownChannel = connected.copy(channel = null)
        assertNull(assess(-60, null, listOf(neighbour), unknownChannel).strongestNeighbourDbm)
        assertNull(assess(-60, null, listOf(neighbour), connected.copy(band = null)).strongestNeighbourDbm)
    }

    @Test
    fun `expected link speed follows the MCS the signal clears`() {
        assertEquals(1200, LinkRates.expectedMbps(-40, ChannelWidth.MHZ_80, WifiStandard.WIFI_6, 1200))
        // -60 dBm on 80 MHz clears MCS 5 (64-QAM 2/3) of 11.
        assertEquals(576, LinkRates.expectedMbps(-60, ChannelWidth.MHZ_80, WifiStandard.WIFI_6, 1200))
        assertEquals(0, LinkRates.expectedMbps(-95, ChannelWidth.MHZ_20, WifiStandard.WIFI_4, 144))
        assertEquals(7, LinkRates.topMcs(WifiStandard.LEGACY))
        assertEquals(9, LinkRates.topMcs(WifiStandard.WIFI_5))
        assertEquals(13, LinkRates.topMcs(WifiStandard.WIFI_7))
    }
}
