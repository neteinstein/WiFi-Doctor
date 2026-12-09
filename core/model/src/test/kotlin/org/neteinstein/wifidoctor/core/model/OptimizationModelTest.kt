package org.neteinstein.wifidoctor.core.model

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test

class OptimizationModelTest {
    private fun network(bssid: String, ssid: String, band: WifiBand = WifiBand.GHZ_2_4, channel: Int = 6, rssiDbm: Int = -50) = WifiNetwork(
        bssid = bssid,
        ssid = ssid,
        band = band,
        frequencyMhz = WifiChannels.frequencyFromChannel(channel, band),
        channel = channel,
        channelWidth = ChannelWidth.MHZ_20,
        occupiedRanges = listOf(WifiChannels.channelRange(channel, band)),
        rssiDbm = rssiDbm,
        security = WifiSecurity.WPA2,
        standard = WifiStandard.WIFI_6,
        lastSeenMillis = 0L,
    )

    @Test
    fun `2_4 GHz blocks are the three non-overlapping channels, at 20 MHz only`() {
        val blocks = WifiChannels.channelBlocks(WifiBand.GHZ_2_4, 20)

        assertEquals(listOf(1, 6, 11), blocks.map { it.primaryChannel })
        assertEquals(FrequencyRange(2402, 2422), blocks.first().range)
        assertTrue(WifiChannels.channelBlocks(WifiBand.GHZ_2_4, 40).isEmpty())
    }

    @Test
    fun `5 GHz blocks follow the standard channelisation`() {
        val blocks80 = WifiChannels.channelBlocks(WifiBand.GHZ_5, 80)
        assertEquals(listOf(36, 52, 100, 116, 132, 149, 165), blocks80.map { it.primaryChannel })
        assertEquals(FrequencyRange(5170, 5250), blocks80.first().range)
        assertFalse(blocks80.first().isDfs)
        assertTrue(blocks80[1].isDfs)

        assertEquals(listOf(36, 100, 149), WifiChannels.channelBlocks(WifiBand.GHZ_5, 160).map { it.primaryChannel })
        assertEquals(listOf(36, 44, 52, 60), WifiChannels.channelBlocks(WifiBand.GHZ_5, 40).take(4).map { it.primaryChannel })
        assertTrue(WifiChannels.channelBlocks(WifiBand.GHZ_5, 10).isEmpty())
    }

    @Test
    fun `6 GHz blocks announce a preferred scanning channel`() {
        val blocks80 = WifiChannels.channelBlocks(WifiBand.GHZ_6, 80)
        assertEquals(14, blocks80.size)
        assertEquals(listOf(1, 5, 9, 13), blocks80.first().channels)
        assertEquals(5, blocks80.first().primaryChannel)
        assertEquals(listOf(5, 69, 133), WifiChannels.channelBlocks(WifiBand.GHZ_6, 320).map { it.primaryChannel })
        // A 20 MHz block off the PSC grid falls back to its only channel.
        assertEquals(1, WifiChannels.channelBlocks(WifiBand.GHZ_6, 20).first().primaryChannel)
    }

    @Test
    fun `channel width resolves contiguous widths only`() {
        assertEquals(ChannelWidth.MHZ_80, ChannelWidth.ofMhz(80))
        assertEquals(ChannelWidth.MHZ_160, ChannelWidth.ofMhz(160))
        assertNull(ChannelWidth.ofMhz(30))
    }

    @Test
    fun `networks are owned by SSID, hidden ones by BSSID`() {
        val home = network("A0:00:00:00:00:01", "Home")
        val hidden = network("A0:00:00:00:00:02", "")
        val owned = OwnedNetworks(setOf(NetworkKey.Ssid("Home"), NetworkKey.HiddenBssid("a0:00:00:00:00:02")))

        assertTrue(owned.isOwned(home))
        assertTrue(owned.isOwned(home.copy(bssid = "b0:00:00:00:00:09", band = WifiBand.GHZ_5)))
        assertTrue(owned.isOwned(hidden))
        assertFalse(owned.isOwned(network("c", "Neighbour")))
        assertFalse(owned.isEmpty)
        assertTrue(OwnedNetworks().isEmpty)
    }

    @Test
    fun `networks group by key, strongest first, radios by band`() {
        val groups = listOf(
            network("a", "Home", WifiBand.GHZ_5, channel = 36, rssiDbm = -60),
            network("b", "Cafe", rssiDbm = -45),
            network("c", "Home", rssiDbm = -50),
            network("d", "", rssiDbm = -70),
        ).groupByNetwork()

        assertEquals(listOf("Cafe", "Home", ""), groups.map { it.name })
        val home = groups[1]
        assertEquals(listOf("c", "a"), home.radios.map { it.bssid })
        assertEquals(listOf(WifiBand.GHZ_2_4, WifiBand.GHZ_5), home.bands)
        assertEquals(-50, home.strongestRssiDbm)
        assertTrue(home.isInRange)
        assertTrue(groups[2].isHidden)
        assertFalse(NetworkGroup(NetworkKey.Ssid("Away"), emptyList()).isInRange)
    }

    @Test
    fun `report orders tips by impact and scores them`() {
        val home = network("a", "Home")
        val report = OptimizationReport(
            listOf(
                OwnedNetworkReport(
                    NetworkGroup(home.networkKey, listOf(home)),
                    listOf(
                        OptimizationTip.UpgradeRouter(home, TipImpact.LOW),
                        OptimizationTip.ImproveSecurity(home, TipImpact.HIGH, WifiSecurity.WPA3),
                        OptimizationTip.ChangeChannel(
                            network = home,
                            impact = TipImpact.MEDIUM,
                            reason = ChannelChangeReason.CONGESTION,
                            suggestedChannel = 1,
                            suggestedRange = WifiChannels.channelRange(1, WifiBand.GHZ_2_4),
                            currentCongestion = CongestionLevel.HIGH,
                            suggestedCongestion = CongestionLevel.LOW,
                        ),
                    ),
                ),
            ),
        )

        assertEquals(listOf(TipImpact.HIGH, TipImpact.MEDIUM, TipImpact.LOW), report.tips.map { it.impact })
        assertEquals(100 - 20 - 10 - 4, report.score)
        assertEquals(1, report.moves.size)
        assertEquals(ChannelWidth.MHZ_20, report.moves.single().suggestedWidth)
        assertEquals(setOf("a"), report.ownedBssids)
        assertEquals(3, report.tipsFor("A").size)
        assertTrue(report.hasOwnedNetworks)
        assertFalse(OptimizationReport.EMPTY.hasOwnedNetworks)
        assertEquals(100, OptimizationReport.EMPTY.score)
    }

    @Test
    fun `a width change knows whether it widens`() {
        val home = network("a", "Home")
        val tip = OptimizationTip.ChangeWidth(
            network = home,
            impact = TipImpact.LOW,
            suggestedWidth = ChannelWidth.MHZ_40,
            suggestedChannel = 6,
            suggestedRange = FrequencyRange(2427, 2467),
            currentCongestion = CongestionLevel.NONE,
            suggestedCongestion = CongestionLevel.NONE,
        )
        assertTrue(tip.isWider)
        assertFalse(tip.copy(suggestedWidth = ChannelWidth.MHZ_20).isWider)
    }

    @Test
    fun `the connected network is found by BSSID, then by SSID`() {
        val networks = listOf(network("a0:00:00:00:00:01", "Home"), network("a0:00:00:00:00:02", "Cafe"))
        fun connected(ssid: String?, bssid: String?) = ConnectedNetwork(
            ssid = ssid,
            bssid = bssid,
            frequencyMhz = 2437,
            band = WifiBand.GHZ_2_4,
            channel = 6,
            rssiDbm = -50,
            linkSpeedMbps = null,
            standard = WifiStandard.WIFI_6,
        )

        assertEquals(NetworkKey.Ssid("Cafe"), connected(ssid = "Home", bssid = "A0:00:00:00:00:02").networkKeyIn(networks))
        assertEquals(NetworkKey.Ssid("Home"), connected(ssid = "Home", bssid = null).networkKeyIn(networks))
        assertNull(connected(ssid = "", bssid = "ff:ff:ff:ff:ff:ff").networkKeyIn(networks))
        assertNull(connected(ssid = "Elsewhere", bssid = null).networkKeyIn(networks))
    }
}
