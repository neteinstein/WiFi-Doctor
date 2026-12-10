package org.neteinstein.wifidoctor.core.model

import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test

class SurveyAndInterferenceModelTest {
    @Test
    fun `plan distances are in plan widths, so height is scaled by the aspect ratio`() {
        assertEquals(0.5f, PlanPoint(0f, 0f).distanceTo(PlanPoint(0.5f, 0f), aspectRatio = 2f))
        // On a plan twice as wide as tall, its full height is half a width.
        assertEquals(0.5f, PlanPoint(0f, 0f).distanceTo(PlanPoint(0f, 1f), aspectRatio = 2f))
    }

    @Test
    fun `a heatmap is read row by row and knows its cell centres`() {
        val heatmap = Heatmap(columns = 2, rows = 2, cells = listOf(-40, -50, null, -70))
        assertEquals(-50, heatmap[1, 0])
        assertNull(heatmap[0, 1])
        assertEquals(PlanPoint(0.75f, 0.25f), heatmap.centerOf(1, 0))
        assertFailsWith<IllegalArgumentException> { Heatmap(2, 2, listOf(-40)) }
    }

    @Test
    fun `coverage counts the spots good enough for calls and for browsing`() {
        val coverage = Coverage.of(listOf(-60, -67, -69, -75))
        assertEquals(Coverage(spots = 4, callsReady = 2, browsingReady = 3), coverage)
        assertEquals(0.5f, coverage.callsShare)
        assertEquals(0.75f, coverage.browsingShare)
        assertEquals(0f, Coverage.of(emptyList()).callsShare)
        assertEquals(0f, Coverage.of(emptyList()).browsingShare)
    }

    @Test
    fun `path loss falls 10 n dB per decade of distance and is capped close to the router`() {
        val model = PathLossModel(referenceDbm = -40.0, exponent = 3.0)
        assertEquals(-40, model.predictDbm(0.1f))
        assertEquals(-70, model.predictDbm(1f))
        assertEquals(model.predictDbm(0.02f), model.predictDbm(0f))
        assertEquals(-25, PathLossModel(referenceDbm = -20.0, exponent = 2.0).predictDbm(0.05f))
        assertEquals(-100, PathLossModel(referenceDbm = -90.0, exponent = 6.0).predictDbm(1f))
    }

    @Test
    fun `an empty survey has neither points nor router`() {
        assertTrue(SiteSurvey().isEmpty)
        assertFalse(SiteSurvey(router = PlanPoint(0.5f, 0.5f)).isEmpty)
    }

    @Test
    fun `a link sample reports its median speed, wobble and dips`() {
        val sample = LinkSample(
            samples = listOf(-50, -51, -49, -62, -50, -60).mapIndexed { index, rssi ->
                SignalSample(index.toLong(), rssi, rssi + 94, linkSpeedMbps = listOf(400, 380, 420, 90, 410, 100)[index])
            },
        )
        assertEquals(-54, sample.averageDbm)
        assertEquals(400, sample.medianLinkSpeedMbps)
        assertEquals(2, sample.drops)
        assertTrue(sample.stabilityDb!! > 4f)

        val empty = LinkSample(emptyList())
        assertNull(empty.averageDbm)
        assertNull(empty.medianLinkSpeedMbps)
        assertEquals(0, empty.drops)
    }

    @Test
    fun `clues weigh by how telling they are`() {
        assertEquals(3, InterferenceClue.BusyChannel(0.8f, 1).weight)
        assertEquals(2, InterferenceClue.BusyChannel(0.55f, 1).weight)
        assertEquals(2, InterferenceClue.SlowLink(50, 400).weight)
        assertEquals(1, InterferenceClue.UnstableSignal(5f).weight)
        assertEquals(1, InterferenceClue.SignalDrops(3).weight)
    }

    @Test
    fun `suspects depend on the band`() {
        assertTrue(InterferenceSource.MICROWAVE_OVEN in InterferenceSource.on(WifiBand.GHZ_2_4))
        assertTrue(InterferenceSource.RADAR in InterferenceSource.on(WifiBand.GHZ_5))
        assertTrue(InterferenceSource.on(WifiBand.GHZ_6).isEmpty())
    }

    @Test
    fun `a scan log entry counts by band and knows whether anything changed`() {
        val network = WifiNetwork(
            bssid = "a",
            ssid = "Home",
            band = WifiBand.GHZ_5,
            frequencyMhz = 5180,
            channel = 36,
            channelWidth = ChannelWidth.MHZ_20,
            occupiedRanges = listOf(FrequencyRange(5170, 5190)),
            rssiDbm = -60,
            security = WifiSecurity.WPA2,
            standard = WifiStandard.WIFI_6,
            lastSeenMillis = 0,
        )
        val entry = ScanLogEntry(timeMillis = 1, networks = listOf(network))
        assertEquals(mapOf(WifiBand.GHZ_5 to 1), entry.countsByBand)
        assertEquals(1, entry.networkCount)
        assertFalse(entry.hasChanges)
        assertTrue(entry.copy(appeared = listOf(network)).hasChanges)
        assertEquals(-8, SignalChange(network, previousDbm = -52).deltaDb)
    }
}
