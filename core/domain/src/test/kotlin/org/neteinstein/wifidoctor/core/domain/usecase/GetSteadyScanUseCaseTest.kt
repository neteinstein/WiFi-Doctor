package org.neteinstein.wifidoctor.core.domain.usecase

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Test
import org.neteinstein.wifidoctor.core.model.OptimizationTip
import org.neteinstein.wifidoctor.core.model.ScanSample
import org.neteinstein.wifidoctor.core.model.ScanStability
import org.neteinstein.wifidoctor.core.model.WifiBand
import org.neteinstein.wifidoctor.core.model.WifiNetwork
import org.neteinstein.wifidoctor.core.model.WifiScanState
import org.neteinstein.wifidoctor.core.testing.ownedSsids
import org.neteinstein.wifidoctor.core.testing.testNetwork

class GetSteadyScanUseCaseTest {
    private val useCase = GetSteadyScanUseCase()

    /** A scan state whose history is [scans], oldest first, one every [intervalMillis]. */
    private fun scans(vararg scans: List<WifiNetwork>, intervalMillis: Long = SCAN_INTERVAL_MILLIS): WifiScanState = WifiScanState(
        networks = scans.last(),
        lastUpdatedMillis = scans.size * intervalMillis,
        recentScans = scans.mapIndexed { index, networks -> ScanSample((index + 1) * intervalMillis, networks) },
    )

    private fun home(rssiDbm: Int) = testNetwork(bssid = "home", ssid = "Home", channel = 6, rssiDbm = rssiDbm)

    private fun neighbour(rssiDbm: Int, bssid: String = "n1", channel: Int = 1) =
        testNetwork(bssid = bssid, ssid = "Neighbour $bssid", channel = channel, rssiDbm = rssiDbm)

    private fun signals(scan: WifiScanState): Map<String, Int> = useCase(scan).networks.associate { it.bssid to it.rssiDbm }

    @Test
    fun `a single scan is taken as it is, and is not enough to settle`() {
        val steady = useCase(WifiScanState(networks = listOf(neighbour(-70), home(-50)), lastUpdatedMillis = 1))

        assertEquals(listOf("home", "n1"), steady.networks.map { it.bssid })
        assertEquals(ScanStability(scanCount = 1), steady.stability)
        assertFalse(steady.stability.isSettled)
    }

    @Test
    fun `signals are averaged over the scans taken in one spot`() {
        val steady = useCase(
            scans(
                listOf(home(-48), neighbour(-70)),
                listOf(home(-52), neighbour(-74)),
                listOf(home(-50), neighbour(-69)),
            ),
        )

        assertEquals(mapOf("home" to -50, "n1" to -71), steady.networks.associate { it.bssid to it.rssiDbm })
        assertEquals(ScanStability(scanCount = 3), steady.stability)
        assertTrue(steady.stability.isSettled)
    }

    @Test
    fun `an access point the latest scans missed is kept for two scans, then dropped`() {
        val both = listOf(home(-50), neighbour(-72))
        val homeOnly = listOf(home(-50))

        assertEquals(mapOf("home" to -50, "n1" to -72), signals(scans(both, homeOnly, homeOnly)))
        assertEquals(mapOf("home" to -50), signals(scans(both, homeOnly, homeOnly, homeOnly)))
    }

    @Test
    fun `each access point is described by its latest sighting`() {
        val steady = useCase(scans(listOf(neighbour(-60, channel = 1)), listOf(neighbour(-64, channel = 11))))

        val network = steady.networks.single()
        assertEquals(11, network.channel)
        assertEquals(-62, network.rssiDbm)
    }

    @Test
    fun `walking to another room starts the count again`() {
        val livingRoom = listOf(home(-45), neighbour(-80, "n1"), neighbour(-76, "n2"))
        val bedroom = listOf(home(-70), neighbour(-62, "n1"), neighbour(-60, "n2"))

        val steady = useCase(scans(livingRoom, livingRoom, bedroom))

        assertEquals(mapOf("home" to -70, "n1" to -62, "n2" to -60), steady.networks.associate { it.bssid to it.rssiDbm })
        assertEquals(ScanStability(scanCount = 1, hasMoved = true), steady.stability)
        assertFalse(steady.stability.isSettled)
    }

    @Test
    fun `one access point jumping on its own is not movement`() {
        val steady = useCase(
            scans(
                listOf(home(-50), neighbour(-61, "n1"), neighbour(-70, "n2")),
                listOf(home(-50), neighbour(-75, "n1"), neighbour(-70, "n2")),
            ),
        )

        assertEquals(ScanStability(scanCount = 2), steady.stability)
        assertEquals(-68, steady.networks.first { it.bssid == "n1" }.rssiDbm)
    }

    @Test
    fun `a place with none of the same access points is somewhere else`() {
        val steady = useCase(scans(listOf(home(-50), neighbour(-60, "n1")), listOf(neighbour(-55, "n2"), neighbour(-65, "n3"))))

        assertEquals(listOf("n2", "n3"), steady.networks.map { it.bssid })
        assertEquals(ScanStability(scanCount = 1, hasMoved = true), steady.stability)
    }

    @Test
    fun `faint access points coming and going are not movement`() {
        val withFaint = listOf(home(-50), neighbour(-88))
        val withoutFaint = listOf(home(-51))

        assertEquals(ScanStability(scanCount = 2), useCase(scans(withFaint, withoutFaint)).stability)
        assertEquals(ScanStability(scanCount = 2), useCase(scans(withoutFaint, withFaint)).stability)
    }

    @Test
    fun `a slow walk leaves the scans from further back behind`() {
        val steady = useCase(scans(listOf(home(-40)), listOf(home(-44)), listOf(home(-48)), listOf(home(-52))))

        assertEquals(-50, steady.networks.single().rssiDbm)
        assertEquals(ScanStability(scanCount = 2, hasMoved = true), steady.stability)
    }

    @Test
    fun `scans from long ago are left out without calling it movement`() {
        val steady = useCase(scans(listOf(home(-40)), listOf(home(-44)), intervalMillis = 6 * 60_000L))

        assertEquals(-44, steady.networks.single().rssiDbm)
        assertEquals(ScanStability(scanCount = 1), steady.stability)
    }

    @Test
    fun `a scan with no networks says nothing about movement`() {
        val afterWifiCameBack = useCase(scans(listOf(home(-40)), emptyList(), listOf(home(-60))))
        assertEquals(-60, afterWifiCameBack.networks.single().rssiDbm)
        assertEquals(ScanStability(scanCount = 1), afterWifiCameBack.stability)

        val wifiOff = useCase(scans(listOf(home(-40)), emptyList()))
        assertTrue(wifiOff.networks.isEmpty())
        assertEquals(ScanStability(scanCount = 1), wifiOff.stability)
    }

    @Test
    fun `advice that flipped with every scan holds once the scans are averaged`() {
        // Channel 6 is out; 1 and 11 are about as busy as each other, and each scan hears one side 5 dB louder.
        fun scan(channel1Dbm: Int, channel11Dbm: Int) = listOf(testNetwork(bssid = "home", ssid = "Home", channel = 3, rssiDbm = -45)) +
            (1..3).map { neighbour(channel1Dbm, "a$it", channel = 1) } +
            (1..3).map { neighbour(-40, "c$it", channel = 6) } +
            (1..3).map { neighbour(channel11Dbm, "b$it", channel = 11) }
        val history = listOf(scan(-60, -65), scan(-65, -60), scan(-60, -65), scan(-65, -60), scan(-60, -65))
        val getReport = GetOptimizationReportUseCase()
        fun suggestedChannel(networks: List<WifiNetwork>) =
            getReport(networks, ownedSsids("Home"), WifiBand.entries.toSet()).moves.single().let {
                it as OptimizationTip.Move
            }.suggestedChannel

        val fromEachScan = history.map(::suggestedChannel)
        val fromSteadyScans = history.indices.map { latest ->
            suggestedChannel(useCase(scans(*history.take(latest + 1).toTypedArray())).networks)
        }

        assertEquals(listOf(11, 1, 11, 1, 11), fromEachScan)
        assertEquals(listOf(11, 1, 1, 1, 1), fromSteadyScans)
    }

    private companion object {
        const val SCAN_INTERVAL_MILLIS = 40_000L
    }
}
