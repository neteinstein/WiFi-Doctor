package com.neteinstein.wifidoctor.core.domain.usecase

import com.neteinstein.wifidoctor.core.model.WifiBand
import com.neteinstein.wifidoctor.core.testing.ownedSsids
import com.neteinstein.wifidoctor.core.testing.testNetwork
import kotlin.test.assertEquals
import org.junit.Test

class FilterNetworksUseCaseTest {
    private val filter = FilterNetworksUseCase()
    private val networks = listOf(
        testNetwork(bssid = "aa:01", ssid = "Coffee Shop", channel = 11, rssiDbm = -70),
        testNetwork(bssid = "aa:02", ssid = "home", channel = 1, rssiDbm = -40),
        testNetwork(bssid = "bb:03", ssid = "", channel = 6, rssiDbm = -55),
        testNetwork(bssid = "cc:04", ssid = "Office", channel = 36, band = WifiBand.GHZ_5, rssiDbm = -65),
    )

    @Test
    fun `default filter sorts by signal strength`() {
        assertEquals(listOf("aa:02", "bb:03", "cc:04", "aa:01"), filter(networks, NetworkFilter()).map { it.bssid })
    }

    @Test
    fun `filters by band`() {
        assertEquals(listOf("cc:04"), filter(networks, NetworkFilter(band = WifiBand.GHZ_5)).map { it.bssid })
    }

    @Test
    fun `searches ssid, bssid and exact channel case insensitively`() {
        assertEquals(listOf("aa:01"), filter(networks, NetworkFilter(query = "coffee")).map { it.bssid })
        assertEquals(listOf("aa:02", "aa:01"), filter(networks, NetworkFilter(query = " AA: ")).map { it.bssid })
        assertEquals(listOf("cc:04"), filter(networks, NetworkFilter(query = "36")).map { it.bssid })
        assertEquals(emptyList(), filter(networks, NetworkFilter(query = "nothing")))
    }

    @Test
    fun `sorts by name with hidden networks last`() {
        assertEquals(
            listOf("aa:01", "aa:02", "cc:04", "bb:03"),
            filter(networks, NetworkFilter(sortOrder = NetworkSortOrder.NAME)).map { it.bssid },
        )
    }

    @Test
    fun `sorts by band then channel`() {
        assertEquals(
            listOf("aa:02", "bb:03", "aa:01", "cc:04"),
            filter(networks, NetworkFilter(sortOrder = NetworkSortOrder.CHANNEL)).map { it.bssid },
        )
    }

    @Test
    fun `owned-only keeps the user's networks`() {
        val networks = listOf(testNetwork(bssid = "a", ssid = "Home"), testNetwork(bssid = "b", ssid = "Cafe"))

        val result = FilterNetworksUseCase()(networks, NetworkFilter(ownedOnly = true), ownedSsids("Home"))

        assertEquals(listOf("a"), result.map { it.bssid })
        assertEquals(2, FilterNetworksUseCase()(networks, NetworkFilter(), ownedSsids("Home")).size)
    }
}
