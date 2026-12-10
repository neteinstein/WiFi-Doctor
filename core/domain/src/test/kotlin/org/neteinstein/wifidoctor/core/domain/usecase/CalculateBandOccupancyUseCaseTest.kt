package org.neteinstein.wifidoctor.core.domain.usecase

import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test
import org.neteinstein.wifidoctor.core.model.ChannelWidth
import org.neteinstein.wifidoctor.core.model.CongestionLevel
import org.neteinstein.wifidoctor.core.model.FrequencyRange
import org.neteinstein.wifidoctor.core.model.WifiBand
import org.neteinstein.wifidoctor.core.testing.testNetwork

class CalculateBandOccupancyUseCaseTest {
    private val calculate = CalculateBandOccupancyUseCase()

    @Test
    fun `empty band has no occupancy`() {
        val result = calculate(WifiBand.GHZ_5, listOf(testNetwork(band = WifiBand.GHZ_2_4)))

        assertEquals(0, result.networkCount)
        assertEquals(CongestionLevel.NONE, result.congestion)
        assertNull(result.recommendedChannel)
        assertEquals(0f, result.occupiedFraction)
    }

    @Test
    fun `only networks of the requested band are analysed`() {
        val result = calculate(
            WifiBand.GHZ_2_4,
            listOf(
                testNetwork(bssid = "a", channel = 1),
                testNetwork(bssid = "b", channel = 36, band = WifiBand.GHZ_5),
            ),
        )

        assertEquals(listOf("a"), result.networks.map { it.bssid })
        assertEquals(13, result.channels.size)
    }

    @Test
    fun `a 20 MHz network on channel 6 congests overlapping 2_4 GHz channels`() {
        val result = calculate(WifiBand.GHZ_2_4, listOf(testNetwork(channel = 6, rssiDbm = -40)))
        val byChannel = result.channels.associateBy { it.channel }

        // Channel 6 spans 2427-2447 MHz, overlapping channels 3..9 but not 1 or 11.
        (3..9).forEach { assertEquals(1, byChannel.getValue(it).networkCount, "channel $it") }
        listOf(1, 2, 10, 11).forEach { assertEquals(0, byChannel.getValue(it).networkCount, "channel $it") }
        assertTrue(byChannel.getValue(6).congestion > byChannel.getValue(4).congestion)
        assertEquals(-40, byChannel.getValue(6).strongestRssiDbm)
        assertEquals(6, result.busiestChannel)
    }

    @Test
    fun `recommends the quietest non overlapping 2_4 GHz channel`() {
        val result = calculate(
            WifiBand.GHZ_2_4,
            listOf(
                testNetwork(bssid = "a", channel = 1, rssiDbm = -45),
                testNetwork(bssid = "b", channel = 1, rssiDbm = -60),
                testNetwork(bssid = "c", channel = 6, rssiDbm = -50),
                testNetwork(bssid = "d", channel = 11, rssiDbm = -88),
            ),
        )

        assertEquals(11, result.recommendedChannel)
        assertEquals(1, result.busiestChannel)
    }

    @Test
    fun `equally quiet channels do not swap places over a decibel`() {
        fun recommended(channel1Dbm: Int, channel11Dbm: Int) = calculate(
            WifiBand.GHZ_2_4,
            listOf(
                testNetwork(bssid = "a", channel = 1, rssiDbm = channel1Dbm),
                testNetwork(bssid = "b", channel = 6, rssiDbm = -40),
                testNetwork(bssid = "c", channel = 11, rssiDbm = channel11Dbm),
            ),
        ).recommendedChannel

        assertEquals(1, recommended(channel1Dbm = -63, channel11Dbm = -62))
        assertEquals(1, recommended(channel1Dbm = -62, channel11Dbm = -63))
        // A real difference still wins.
        assertEquals(11, recommended(channel1Dbm = -50, channel11Dbm = -75))
    }

    @Test
    fun `strong neighbours weigh more than weak ones`() {
        val strong = calculate(WifiBand.GHZ_2_4, listOf(testNetwork(channel = 1, rssiDbm = -35)))
        val weak = calculate(WifiBand.GHZ_2_4, listOf(testNetwork(channel = 1, rssiDbm = -90)))

        assertTrue(strong.channels.first().congestion > weak.channels.first().congestion * 3)
    }

    @Test
    fun `congestion saturates at 1`() {
        val crowd = (1..12).map { testNetwork(bssid = "n$it", channel = 6, rssiDbm = -30) }

        val result = calculate(WifiBand.GHZ_2_4, crowd)

        assertEquals(1f, result.channels.first { it.channel == 6 }.congestion)
        assertEquals(CongestionLevel.SEVERE, result.channels.first { it.channel == 6 }.level)
    }

    @Test
    fun `wide 5 GHz channels occupy every 20 MHz channel they span`() {
        val network = testNetwork(channel = 36, centerChannel = 42, band = WifiBand.GHZ_5, width = ChannelWidth.MHZ_80)

        val result = calculate(WifiBand.GHZ_5, listOf(network))
        val busy = result.channels.filter { it.networkCount > 0 }.map { it.channel }

        assertEquals(listOf(36, 40, 44, 48), busy)
        assertEquals(FrequencyRange(5170, 5250), result.occupiedSegments.single().range)
        assertEquals(listOf(36, 40, 44, 48), result.occupiedSegments.single().channels)
        assertEquals(80f / WifiBand.GHZ_5.spectrum.widthMhz, result.occupiedFraction)
        // Prefer a free non-DFS channel over free DFS channels.
        assertEquals(149, result.recommendedChannel)
    }

    @Test
    fun `overlapping footprints merge into a single occupied segment`() {
        val result = calculate(
            WifiBand.GHZ_2_4,
            listOf(
                testNetwork(bssid = "a", channel = 1, rssiDbm = -50),
                testNetwork(bssid = "b", channel = 3, rssiDbm = -70),
                testNetwork(bssid = "c", channel = 11, rssiDbm = -60),
            ),
        )

        assertEquals(2, result.occupiedSegments.size)
        val first = result.occupiedSegments.first()
        assertEquals(FrequencyRange(2402, 2432), first.range)
        assertEquals(2, first.networkCount)
        assertEquals(-50, first.strongestRssiDbm)
        assertEquals(1, result.occupiedSegments.last().networkCount)
    }

    @Test
    fun `80 plus 80 networks contribute both segments`() {
        val network = testNetwork(channel = 36, centerChannel = 42, band = WifiBand.GHZ_5, width = ChannelWidth.MHZ_80_PLUS_80)
            .let { it.copy(occupiedRanges = it.occupiedRanges + FrequencyRange.centeredAt(5530, 80)) }

        val result = calculate(WifiBand.GHZ_5, listOf(network))

        assertEquals(2, result.occupiedSegments.size)
        assertEquals(8, result.channels.count { it.networkCount > 0 })
    }

    @Test
    fun `band congestion reflects how busy the candidate channels are`() {
        val quiet = calculate(WifiBand.GHZ_2_4, listOf(testNetwork(channel = 1, rssiDbm = -85)))
        val busy =
            calculate(WifiBand.GHZ_2_4, (1..9).map { testNetwork(bssid = "n$it", channel = listOf(1, 6, 11)[it % 3], rssiDbm = -40) })

        assertEquals(CongestionLevel.LOW, quiet.congestion)
        assertTrue(busy.congestion >= CongestionLevel.HIGH)
    }
}
