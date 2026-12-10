package org.neteinstein.wifidoctor.core.data.router.altice

import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.Test
import org.neteinstein.wifidoctor.core.model.RouterAccessType
import org.neteinstein.wifidoctor.core.model.RouterLine

class AlticeCliTest {
    @Test
    fun `stations come from a table with association and signal columns`() {
        val output = """
            wireless/show-stationinfo --wifi-index=0
            +-------------------+------------+------------+
            ${"\u001B"}[1m| MAC Address       | Associated | RSSI (dBm) |${"\u001B"}[0m
            +-------------------+------------+------------+
            | aa:bb:cc:dd:ee:01 | Yes        | -45        |
            | AA-BB-CC-DD-EE-02 | yes        | -71.5      |
            | aa:bb:cc:dd:ee:03 | No         | -80        |
            | aa:bb:cc:dd:ee:04 | Yes        | 0          |
            | not-a-mac         | Yes        | -40        |
            | aa:bb:cc:dd:ee:05 | Yes |
            +-------------------+------------+------------+
        """.trimIndent().replace("\n", "\r\n")

        assertEquals(
            listOf(
                AlticeStation("AA:BB:CC:DD:EE:01", -45),
                AlticeStation("AA:BB:CC:DD:EE:02", -71),
                AlticeStation("AA:BB:CC:DD:EE:04", null),
                AlticeStation("AA:BB:CC:DD:EE:05", null),
            ),
            AlticeCli.stations(output),
        )
    }

    @Test
    fun `the station column wins over the access point's own`() {
        val output = """
            | BSSID             | Station MAC       | Signal  |
            | 00:11:22:33:44:55 | aa:bb:cc:dd:ee:10 | -60 dBm |
        """.trimIndent()

        assertEquals(listOf(AlticeStation("AA:BB:CC:DD:EE:10", -60)), AlticeCli.stations(output))
    }

    @Test
    fun `stations come from MAC and association rows without a header`() {
        val output = "aa:bb:cc:dd:ee:20 | Yes |\naa:bb:cc:dd:ee:21 | No |\n"

        assertEquals(listOf(AlticeStation("AA:BB:CC:DD:EE:20")), AlticeCli.stations(output))
    }

    @Test
    fun `no stations is an empty list, not an unknown answer`() {
        assertEquals(emptyList(), AlticeCli.stations("No stations connected"))
        assertEquals(emptyList(), AlticeCli.stations("Station count: 0"))
        assertEquals(emptyList(), AlticeCli.stations("| MAC Address | Associated |\n"))
    }

    @Test
    fun `errors and unknown output are not understood`() {
        assertNull(AlticeCli.stations("Unknown command 'show-stationinfo'"))
        assertNull(AlticeCli.stations("usage: show-stationinfo --wifi-index=<0|1>"))
        assertNull(AlticeCli.stations("Wireless interface is down"))
    }

    @Test
    fun `leases come from a table with MAC, IP and host name columns`() {
        val output = """
            | DHCP leases |
            | MAC Address       | IP Address   | Hostname | Expires |
            | aa:bb:cc:dd:ee:01 | 192.168.1.10 | pixel    | 3600    |
            | aa:bb:cc:dd:ee:02 | N/A          | -        | 0       |
            | bad               | 192.168.1.12 | x        | 0       |
            | aa:bb:cc:dd:ee:03 | 192.168.1.13 |
        """.trimIndent()

        assertEquals(
            mapOf(
                "AA:BB:CC:DD:EE:01" to AlticeLease("AA:BB:CC:DD:EE:01", "192.168.1.10", "pixel"),
                "AA:BB:CC:DD:EE:02" to AlticeLease("AA:BB:CC:DD:EE:02", null, null),
            ),
            AlticeCli.leases(output),
        )
    }

    @Test
    fun `a lease table without host names still gives addresses`() {
        assertEquals(
            mapOf("AA:BB:CC:DD:EE:01" to AlticeLease("AA:BB:CC:DD:EE:01", "192.168.1.10", null)),
            AlticeCli.leases("| MAC | IP |\n| aa:bb:cc:dd:ee:01 | 192.168.1.10 |"),
        )
    }

    @Test
    fun `no leases is an empty map, errors and other output unknown`() {
        assertEquals(emptyMap(), AlticeCli.leases("No leases"))
        assertNull(AlticeCli.leases("Command not found"))
        assertNull(AlticeCli.leases("| something | else |"))
    }

    @Test
    fun `optical levels and link status are read, typo included`() {
        val output = """
            Link status              : Up
            Received Optical Level   : -19.52 dBm
            Transmited Optical Level : 2.31 dBm
        """.trimIndent()

        assertEquals(
            RouterLine(accessType = RouterAccessType.FIBRE, isUp = true, opticalRxDbm = -19.52, opticalTxDbm = 2.31),
            AlticeCli.optical(output),
        )
        assertEquals(
            RouterLine(accessType = RouterAccessType.FIBRE, isUp = false, opticalTxDbm = 1.5),
            AlticeCli.optical("Link status: Down\nTransmitted Optical Level: 1.5"),
        )
    }

    @Test
    fun `optical output without levels or with an error is unknown`() {
        assertNull(AlticeCli.optical("Optical module not present"))
        assertNull(AlticeCli.optical("Permission denied"))
    }

    @Test
    fun `MAC addresses are normalised`() {
        assertEquals("AA:BB:CC:DD:EE:FF", AlticeCli.mac("aabb.ccdd.eeff"))
        assertEquals("AA:BB:CC:DD:EE:FF", AlticeCli.mac(" aa-bb-cc-dd-ee-ff "))
        assertNull(AlticeCli.mac("aa:bb:cc:dd:ee"))
        assertNull(AlticeCli.mac("zz"))
    }
}
