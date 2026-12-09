package org.neteinstein.wifidoctor.core.model

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test

class WifiChannelsTest {
    @Test
    fun `maps 2_4 GHz frequencies to channels`() {
        assertEquals(1, WifiChannels.channelFromFrequency(2412))
        assertEquals(6, WifiChannels.channelFromFrequency(2437))
        assertEquals(11, WifiChannels.channelFromFrequency(2462))
        assertEquals(13, WifiChannels.channelFromFrequency(2472))
        assertEquals(14, WifiChannels.channelFromFrequency(2484))
    }

    @Test
    fun `maps 5 GHz frequencies to channels`() {
        assertEquals(36, WifiChannels.channelFromFrequency(5180))
        assertEquals(100, WifiChannels.channelFromFrequency(5500))
        assertEquals(149, WifiChannels.channelFromFrequency(5745))
        assertEquals(165, WifiChannels.channelFromFrequency(5825))
    }

    @Test
    fun `maps 6 GHz frequencies to channels including the special channel 2`() {
        assertEquals(1, WifiChannels.channelFromFrequency(5955))
        assertEquals(2, WifiChannels.channelFromFrequency(5935))
        assertEquals(37, WifiChannels.channelFromFrequency(6135))
        assertEquals(233, WifiChannels.channelFromFrequency(7115))
    }

    @Test
    fun `returns null for frequencies outside of Wi-Fi bands`() {
        assertNull(WifiChannels.channelFromFrequency(900))
        assertNull(WifiChannels.channelFromFrequency(2400))
        assertNull(WifiChannels.channelFromFrequency(60_000))
    }

    @Test
    fun `channel to frequency round trips for every displayed channel`() {
        WifiBand.entries.forEach { band ->
            WifiChannels.channelsFor(band).forEach { channel ->
                val frequency = WifiChannels.frequencyFromChannel(channel, band)
                assertEquals(channel, WifiChannels.channelFromFrequency(frequency), "band=$band channel=$channel")
                assertEquals(band, WifiBand.fromFrequency(frequency))
            }
        }
        assertEquals(2484, WifiChannels.frequencyFromChannel(14, WifiBand.GHZ_2_4))
        assertEquals(5935, WifiChannels.frequencyFromChannel(2, WifiBand.GHZ_6))
    }

    @Test
    fun `exposes the expected channel plans`() {
        assertEquals(13, WifiChannels.channelsFor(WifiBand.GHZ_2_4).size)
        assertEquals(28, WifiChannels.channelsFor(WifiBand.GHZ_5).size)
        assertEquals(59, WifiChannels.channelsFor(WifiBand.GHZ_6).size)
        assertEquals(listOf(1, 6, 11), WifiChannels.recommendableChannels(WifiBand.GHZ_2_4))
        assertEquals(WifiChannels.channelsFor(WifiBand.GHZ_5), WifiChannels.recommendableChannels(WifiBand.GHZ_5))
        assertEquals(15, WifiChannels.recommendableChannels(WifiBand.GHZ_6).size)
        assertTrue(WifiChannels.recommendableChannels(WifiBand.GHZ_6).all { it in WifiChannels.channelsFor(WifiBand.GHZ_6) })
    }

    @Test
    fun `channel range covers 20 MHz around the centre frequency`() {
        assertEquals(FrequencyRange(2427, 2447), WifiChannels.channelRange(6, WifiBand.GHZ_2_4))
        assertEquals(FrequencyRange(5170, 5190), WifiChannels.channelRange(36, WifiBand.GHZ_5))
    }

    @Test
    fun `only 5 GHz radar channels are DFS`() {
        assertFalse(WifiChannels.isDfs(36, WifiBand.GHZ_5))
        assertFalse(WifiChannels.isDfs(149, WifiBand.GHZ_5))
        assertTrue(WifiChannels.isDfs(52, WifiBand.GHZ_5))
        assertTrue(WifiChannels.isDfs(100, WifiBand.GHZ_5))
        assertFalse(WifiChannels.isDfs(52, WifiBand.GHZ_6))
        assertFalse(WifiChannels.isDfs(6, WifiBand.GHZ_2_4))
    }
}
