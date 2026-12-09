package com.neteinstein.wifidoctor.core.domain.usecase

import com.neteinstein.wifidoctor.core.model.CongestionLevel
import com.neteinstein.wifidoctor.core.model.WifiBand
import com.neteinstein.wifidoctor.core.testing.testConnectedNetwork
import com.neteinstein.wifidoctor.core.testing.testNetwork
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.Test

class GetChannelAdviceUseCaseTest {
    private val advice = GetChannelAdviceUseCase(CalculateBandOccupancyUseCase())

    @Test
    fun `no advice without a connection or a known channel`() {
        assertNull(advice(null, emptyList()))
        assertNull(advice(testConnectedNetwork().copy(band = null), emptyList()))
        assertNull(advice(testConnectedNetwork().copy(channel = null), emptyList()))
    }

    @Test
    fun `suggests a quieter channel when the current one is crowded`() {
        val neighbours = (1..4).map { testNetwork(bssid = "n$it", channel = 6, rssiDbm = -45) }

        val result = advice(testConnectedNetwork(bssid = "own", channel = 6), neighbours)!!

        assertEquals(6, result.currentChannel)
        assertEquals(WifiBand.GHZ_2_4, result.band)
        assertEquals(1, result.suggestedChannel)
        assertEquals(CongestionLevel.SEVERE, result.currentCongestion)
    }

    @Test
    fun `own access point does not count as interference`() {
        val own = testNetwork(bssid = "aa:bb:cc:dd:ee:01", channel = 6, rssiDbm = -30)

        val result = advice(testConnectedNetwork(bssid = "AA:BB:CC:DD:EE:01", channel = 6), listOf(own))!!

        assertNull(result.suggestedChannel)
        assertEquals(CongestionLevel.NONE, result.currentCongestion)
    }

    @Test
    fun `does not suggest switching for a marginal improvement`() {
        val neighbours = listOf(testNetwork(bssid = "weak", channel = 6, rssiDbm = -88))

        val result = advice(testConnectedNetwork(bssid = null, channel = 6), neighbours)!!

        assertNull(result.suggestedChannel)
    }
}
