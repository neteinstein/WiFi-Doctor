package org.neteinstein.wifidoctor.core.domain.usecase

import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import org.junit.Test
import org.neteinstein.wifidoctor.core.model.ChannelChangeReason
import org.neteinstein.wifidoctor.core.model.ChannelWidth
import org.neteinstein.wifidoctor.core.model.NetworkKey
import org.neteinstein.wifidoctor.core.model.OptimizationReport
import org.neteinstein.wifidoctor.core.model.OptimizationTip
import org.neteinstein.wifidoctor.core.model.OwnedNetworks
import org.neteinstein.wifidoctor.core.model.TipImpact
import org.neteinstein.wifidoctor.core.model.WifiBand
import org.neteinstein.wifidoctor.core.model.WifiNetwork
import org.neteinstein.wifidoctor.core.model.WifiSecurity
import org.neteinstein.wifidoctor.core.model.WifiStandard
import org.neteinstein.wifidoctor.core.testing.ownedSsids
import org.neteinstein.wifidoctor.core.testing.testNetwork

class GetOptimizationReportUseCaseTest {
    private val useCase = GetOptimizationReportUseCase()
    private val allBands = WifiBand.entries.toSet()

    private fun report(networks: List<WifiNetwork>, owned: OwnedNetworks, bands: Set<WifiBand> = allBands): OptimizationReport =
        useCase(networks, owned, bands)

    /** A secure, modern access point, so only the behaviour under test produces tips. */
    private fun ap(
        bssid: String,
        ssid: String,
        channel: Int,
        band: WifiBand = WifiBand.GHZ_2_4,
        width: ChannelWidth = ChannelWidth.MHZ_20,
        rssiDbm: Int = -50,
        centerChannel: Int = channel,
        standard: WifiStandard = WifiStandard.WIFI_6,
    ) = testNetwork(
        bssid = bssid,
        ssid = ssid,
        channel = channel,
        band = band,
        width = width,
        rssiDbm = rssiDbm,
        security = WifiSecurity.WPA3,
        standard = standard,
        centerChannel = centerChannel,
    )

    private inline fun <reified T : OptimizationTip> OptimizationReport.single(): T = tips.filterIsInstance<T>().single()

    @Test
    fun `nothing to report until the user owns a network`() {
        assertSame(OptimizationReport.EMPTY, report(listOf(ap("a", "Home", 6)), OwnedNetworks()))
    }

    @Test
    fun `a crowded channel moves to the quietest one, and neighbours are never told to change`() {
        val networks = listOf(
            ap("home", "Home", 6, rssiDbm = -45),
            ap("n1", "Neighbour 1", 6, rssiDbm = -40),
            ap("n2", "Neighbour 2", 6, rssiDbm = -45),
            ap("n3", "Neighbour 3", 11, rssiDbm = -70),
        )

        val result = report(networks, ownedSsids("Home"))

        val tip = result.single<OptimizationTip.ChangeChannel>()
        assertEquals("home", tip.network.bssid)
        assertEquals(ChannelChangeReason.CONGESTION, tip.reason)
        assertEquals(1, tip.suggestedChannel)
        assertTrue(tip.currentCongestion > tip.suggestedCongestion)
        assertTrue(result.tips.all { it.network.ssid == "Home" })
    }

    @Test
    fun `a channel that is already the best stays put`() {
        val networks = listOf(ap("home", "Home", 1), ap("n1", "Neighbour", 6, rssiDbm = -40))

        assertTrue(report(networks, ownedSsids("Home")).moves.isEmpty())
    }

    @Test
    fun `small gains are not worth a channel switch`() {
        val networks = listOf(ap("home", "Home", 6), ap("n1", "Neighbour", 6, rssiDbm = -88))

        assertTrue(report(networks, ownedSsids("Home")).moves.isEmpty())
    }

    @Test
    fun `an off-grid 2_4 GHz channel moves onto 1, 6 or 11`() {
        val result = report(listOf(ap("home", "Home", 3)), ownedSsids("Home"))

        val tip = result.single<OptimizationTip.ChangeChannel>()
        assertEquals(ChannelChangeReason.OVERLAPPING_CHANNELS, tip.reason)
        assertTrue(tip.suggestedChannel in listOf(1, 6, 11))
        assertEquals(TipImpact.MEDIUM, tip.impact)
    }

    @Test
    fun `equally quiet channels do not swap places over a decibel`() {
        fun suggested(channel1Dbm: Int, channel11Dbm: Int) = report(
            listOf(
                ap("home", "Home", 3),
                ap("n1", "Neighbour 1", 1, rssiDbm = channel1Dbm),
                ap("n6", "Neighbour 6", 6, rssiDbm = -40),
                ap("n11", "Neighbour 11", 11, rssiDbm = channel11Dbm),
            ),
            ownedSsids("Home"),
        ).single<OptimizationTip.ChangeChannel>().suggestedChannel

        assertEquals(1, suggested(channel1Dbm = -63, channel11Dbm = -62))
        assertEquals(1, suggested(channel1Dbm = -62, channel11Dbm = -63))
        // A real difference still wins.
        assertEquals(11, suggested(channel1Dbm = -50, channel11Dbm = -75))
    }

    @Test
    fun `40 MHz on 2_4 GHz is narrowed to 20 MHz`() {
        val networks = listOf(
            ap("home", "Home", 6, width = ChannelWidth.MHZ_40, centerChannel = 8),
            ap("n1", "Neighbour", 11, rssiDbm = -60),
        )

        val tip = report(networks, ownedSsids("Home")).single<OptimizationTip.ChangeWidth>()
        assertEquals(ChannelWidth.MHZ_20, tip.suggestedWidth)
        assertEquals(TipImpact.HIGH, tip.impact)
        assertEquals(1, tip.suggestedChannel)
        assertTrue(!tip.isWider)
    }

    @Test
    fun `40 MHz on an empty 2_4 GHz band is a lower-impact narrowing`() {
        val tip = report(listOf(ap("home", "Home", 6, width = ChannelWidth.MHZ_40, centerChannel = 8)), ownedSsids("Home"))
            .single<OptimizationTip.ChangeWidth>()

        assertEquals(TipImpact.MEDIUM, tip.impact)
    }

    @Test
    fun `two of the user's own networks on one channel are separated`() {
        val networks = listOf(ap("home", "Home", 6, rssiDbm = -40), ap("office", "Office", 6, rssiDbm = -55))

        val result = report(networks, ownedSsids("Home", "Office"))

        val tip = result.single<OptimizationTip.ChangeChannel>()
        assertEquals(ChannelChangeReason.OWN_INTERFERENCE, tip.reason)
        assertEquals(TipImpact.HIGH, tip.impact)
        assertEquals("home", tip.network.bssid)
        assertEquals("Office", tip.conflictingNetwork?.ssid)
        assertTrue(tip.suggestedChannel != 6)
    }

    @Test
    fun `one owned network clashing with a neighbour's network is plain congestion`() {
        val networks = listOf(ap("home", "Home", 6, rssiDbm = -40), ap("office", "Office", 6, rssiDbm = -45))

        val tip = report(networks, ownedSsids("Home")).single<OptimizationTip.ChangeChannel>()

        assertEquals(ChannelChangeReason.CONGESTION, tip.reason)
        assertNull(tip.conflictingNetwork)
    }

    @Test
    fun `mesh nodes sharing a channel on purpose are left together`() {
        val networks = listOf(ap("node1", "Home", 6, rssiDbm = -45), ap("node2", "Home", 6, rssiDbm = -70))

        assertTrue(report(networks, ownedSsids("Home")).moves.isEmpty())
    }

    @Test
    fun `a quiet DFS channel is swapped for an equally quiet non-DFS one`() {
        val home =
            ap("home", "Home", 100, band = WifiBand.GHZ_5, width = ChannelWidth.MHZ_80, centerChannel = 106, standard = WifiStandard.WIFI_5)

        val tip = report(listOf(home), ownedSsids("Home")).single<OptimizationTip.ChangeChannel>()

        assertEquals(ChannelChangeReason.DFS, tip.reason)
        assertEquals(TipImpact.LOW, tip.impact)
        assertEquals(36, tip.suggestedChannel)
    }

    @Test
    fun `160 MHz in busy 5 GHz spectrum is narrowed to a quiet 80 MHz channel`() {
        val neighbours = listOf(42, 122, 155).flatMap { center ->
            (1..3).map { i ->
                ap(
                    "n$center-$i",
                    "Neighbour $center",
                    center - 6,
                    WifiBand.GHZ_5,
                    ChannelWidth.MHZ_80,
                    rssiDbm = -35,
                    centerChannel = center,
                )
            }
        }
        val home = ap("home", "Home", 36, WifiBand.GHZ_5, ChannelWidth.MHZ_160, rssiDbm = -45, centerChannel = 50)

        val tip = report(neighbours + home, ownedSsids("Home")).single<OptimizationTip.ChangeWidth>()

        assertEquals(ChannelWidth.MHZ_80, tip.suggestedWidth)
        assertEquals(52, tip.suggestedChannel)
        assertEquals(TipImpact.MEDIUM, tip.impact)
    }

    @Test
    fun `narrow channels in clean spectrum are widened`() {
        val home5 = ap("home5", "Home", 36, WifiBand.GHZ_5, ChannelWidth.MHZ_20)
        val home6 = ap("home6", "Home", 37, WifiBand.GHZ_6, ChannelWidth.MHZ_80, centerChannel = 39)

        val tips = report(listOf(home5, home6), ownedSsids("Home")).tips.filterIsInstance<OptimizationTip.ChangeWidth>()

        val five = tips.single { it.network.band == WifiBand.GHZ_5 }
        assertEquals(ChannelWidth.MHZ_80, five.suggestedWidth)
        assertEquals(36, five.suggestedChannel)
        assertEquals(TipImpact.LOW, five.impact)
        assertTrue(five.isWider)
        val six = tips.single { it.network.band == WifiBand.GHZ_6 }
        assertEquals(ChannelWidth.MHZ_160, six.suggestedWidth)
        assertEquals(5, six.suggestedChannel)
    }

    @Test
    fun `Wi-Fi 4 access points are not told to use 80 MHz`() {
        val home = ap("home", "Home", 36, WifiBand.GHZ_5, ChannelWidth.MHZ_40, centerChannel = 38, standard = WifiStandard.WIFI_4)

        assertTrue(report(listOf(home), ownedSsids("Home")).tips.none { it is OptimizationTip.ChangeWidth })
    }

    @Test
    fun `weak security is flagged by how weak it is`() {
        fun securityTip(security: WifiSecurity, standard: WifiStandard = WifiStandard.WIFI_6) = report(
            listOf(testNetwork(bssid = "home", ssid = "Home", channel = 1, security = security, standard = standard)),
            ownedSsids("Home"),
        ).tips.filterIsInstance<OptimizationTip.ImproveSecurity>().singleOrNull()

        assertEquals(TipImpact.HIGH, securityTip(WifiSecurity.OPEN)?.impact)
        assertEquals(TipImpact.HIGH, securityTip(WifiSecurity.WEP)?.impact)
        assertEquals(TipImpact.HIGH, securityTip(WifiSecurity.WPA)?.impact)
        assertEquals(TipImpact.LOW, securityTip(WifiSecurity.WPA2)?.impact)
        assertEquals(WifiSecurity.WPA3, securityTip(WifiSecurity.WPA2)?.suggestedSecurity)
        assertNull(securityTip(WifiSecurity.WPA2, WifiStandard.WIFI_5))
        assertNull(securityTip(WifiSecurity.WPA3))
        assertNull(securityTip(WifiSecurity.OWE))
        assertNull(securityTip(WifiSecurity.ENTERPRISE))
    }

    @Test
    fun `a weak signal and an old router get their own tips`() {
        val result = report(listOf(ap("home", "Home", 1, rssiDbm = -82, standard = WifiStandard.WIFI_4)), ownedSsids("Home"))

        assertEquals(TipImpact.MEDIUM, result.single<OptimizationTip.WeakSignal>().impact)
        assertEquals(TipImpact.LOW, result.single<OptimizationTip.UpgradeRouter>().impact)
    }

    @Test
    fun `a network only on 2_4 GHz is asked to turn on 5 GHz when the phone supports it`() {
        val home = ap("home", "Home", 1)

        assertEquals(WifiBand.GHZ_5, report(listOf(home), ownedSsids("Home")).single<OptimizationTip.EnableBand>().band)
        assertTrue(report(listOf(home), ownedSsids("Home"), setOf(WifiBand.GHZ_2_4)).tips.none { it is OptimizationTip.EnableBand })
        val dualBand = listOf(home, ap("home5", "Home", 36, WifiBand.GHZ_5, ChannelWidth.MHZ_80, centerChannel = 42))
        assertTrue(report(dualBand, ownedSsids("Home")).tips.none { it is OptimizationTip.EnableBand })
    }

    @Test
    fun `owned networks out of range are listed last, without tips`() {
        val networks = listOf(ap("home", "Home", 1, rssiDbm = -60), ap("cafe", "Cafe", 6, rssiDbm = -40))
        val owned = OwnedNetworks(setOf(NetworkKey.Ssid("Away"), NetworkKey.Ssid("Home"), NetworkKey.Ssid("Cafe")))

        val result = report(networks, owned)

        assertEquals(listOf("Cafe", "Home", "Away"), result.networks.map { it.group.name })
        val away = result.networks.last()
        assertTrue(away.tips.isEmpty())
        assertTrue(!away.group.isInRange)
    }

    @Test
    fun `hidden networks are owned by BSSID`() {
        val hidden = testNetwork(bssid = "AA:BB:CC:00:00:01", ssid = "", channel = 3, security = WifiSecurity.WPA3)

        val result = report(listOf(hidden), OwnedNetworks(setOf(NetworkKey.HiddenBssid("aa:bb:cc:00:00:01"))))

        assertIs<OptimizationTip.ChangeChannel>(result.tips.first())
        assertTrue(result.networks.single().group.isHidden)
    }
}
