package org.neteinstein.wifidoctor.core.domain.usecase

import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Test
import org.neteinstein.wifidoctor.core.model.RouterAccessType
import org.neteinstein.wifidoctor.core.model.RouterCheck
import org.neteinstein.wifidoctor.core.model.RouterCheckKind
import org.neteinstein.wifidoctor.core.model.RouterCheckSeverity
import org.neteinstein.wifidoctor.core.model.RouterClient
import org.neteinstein.wifidoctor.core.model.RouterClientLink
import org.neteinstein.wifidoctor.core.model.RouterInfo
import org.neteinstein.wifidoctor.core.model.RouterLine
import org.neteinstein.wifidoctor.core.model.RouterRadio
import org.neteinstein.wifidoctor.core.model.RouterSnapshot
import org.neteinstein.wifidoctor.core.model.WifiBand
import org.neteinstein.wifidoctor.core.testing.sampleRouterSnapshot

class GetRouterChecksUseCaseTest {
    private val checks = GetRouterChecksUseCase()

    /** A tidy router: auto channels, 20 MHz on 2.4 GHz, 80 MHz on 5 GHz outside DFS, full power, no 802.11b. */
    private val radio24 = RouterRadio(
        band = WifiBand.GHZ_2_4,
        isEnabled = true,
        channel = 1,
        isAutoChannel = true,
        widthMhz = 20,
        transmitPowerPercent = 100,
        standards = listOf("g", "n", "ax"),
    )
    private val radio5 = RouterRadio(
        band = WifiBand.GHZ_5,
        isEnabled = true,
        channel = 36,
        isAutoChannel = true,
        widthMhz = 80,
        transmitPowerPercent = 100,
        standards = listOf("a", "n", "ac", "ax"),
    )

    private fun run(
        line: RouterLine? = null,
        radios: List<RouterRadio> = listOf(radio24, radio5),
        clients: List<RouterClient> = emptyList(),
        uptimeSeconds: Long? = null,
    ): List<RouterCheck> = checks(RouterSnapshot(RouterInfo(uptimeSeconds = uptimeSeconds), line, radios, clients))

    private fun kinds(checks: List<RouterCheck>) = checks.map { it.kind }

    private fun wifi(name: String?, rssi: Int?, band: WifiBand = WifiBand.GHZ_5, ip: String? = null, mac: String? = null) =
        RouterClient(macAddress = mac, ipAddress = ip, name = name, link = RouterClientLink.WIFI, band = band, rssiDbm = rssi)

    @Test
    fun `a tidy router is all good`() {
        assertEquals(listOf(RouterCheck(RouterCheckKind.ALL_GOOD, RouterCheckSeverity.GOOD)), run())
        assertEquals(listOf(RouterCheck(RouterCheckKind.ALL_GOOD, RouterCheckSeverity.GOOD)), checks(RouterSnapshot()))
    }

    @Test
    fun `a line that is down is the problem`() {
        assertEquals(listOf(RouterCheck(RouterCheckKind.LINE_DOWN, RouterCheckSeverity.PROBLEM)), run(line = RouterLine(isUp = false)))
        assertEquals(listOf(RouterCheckKind.ALL_GOOD), kinds(run(line = RouterLine(isUp = true))))
        assertEquals(listOf(RouterCheckKind.ALL_GOOD), kinds(run(line = RouterLine(accessType = RouterAccessType.FIBRE))))
    }

    @Test
    fun `fibre power outside what the receiver handles is a problem`() {
        listOf(-27.1, -30.0, -7.9, -3.0).forEach { rx ->
            assertEquals(
                listOf(RouterCheck(RouterCheckKind.OPTICAL_POWER_OUT_OF_RANGE, RouterCheckSeverity.PROBLEM, value = rx)),
                run(line = RouterLine(opticalRxDbm = rx)),
                "$rx dBm",
            )
        }
    }

    @Test
    fun `fibre power within 3 dB of the limit is marginal`() {
        listOf(-27.0, -25.5, -24.1).forEach { rx ->
            assertEquals(
                listOf(RouterCheck(RouterCheckKind.OPTICAL_POWER_MARGINAL, RouterCheckSeverity.WARNING, value = rx)),
                run(line = RouterLine(opticalRxDbm = rx)),
                "$rx dBm",
            )
        }
        listOf(-24.0, -19.4, -8.0).forEach { rx ->
            assertEquals(listOf(RouterCheckKind.ALL_GOOD), kinds(run(line = RouterLine(opticalRxDbm = rx))), "$rx dBm")
        }
    }

    @Test
    fun `a DSL noise margin under 6 dB is a warning`() {
        assertEquals(
            listOf(RouterCheck(RouterCheckKind.DSL_LOW_SNR_MARGIN, RouterCheckSeverity.WARNING, value = 5.9)),
            run(line = RouterLine(accessType = RouterAccessType.DSL, downstreamSnrMarginDb = 5.9)),
        )
        assertEquals(listOf(RouterCheckKind.ALL_GOOD), kinds(run(line = RouterLine(downstreamSnrMarginDb = 6.0))))
    }

    @Test
    fun `5 GHz switched off while 2,4 GHz is on is a warning`() {
        assertEquals(
            listOf(RouterCheck(RouterCheckKind.BAND_5_GHZ_OFF, RouterCheckSeverity.WARNING, band = WifiBand.GHZ_5)),
            run(radios = listOf(radio24, radio5.copy(isEnabled = false))),
        )
        assertEquals(
            listOf(RouterCheckKind.ALL_GOOD),
            kinds(run(radios = listOf(radio24.copy(isEnabled = false), radio5.copy(isEnabled = false)))),
            "Wi-Fi off altogether is the user's choice",
        )
        assertEquals(listOf(RouterCheckKind.ALL_GOOD), kinds(run(radios = listOf(radio24))), "a router without 5 GHz")
    }

    @Test
    fun `40 MHz on 2,4 GHz is a warning`() {
        assertEquals(
            listOf(RouterCheck(RouterCheckKind.WIDE_2_4_GHZ_CHANNEL, RouterCheckSeverity.WARNING, WifiBand.GHZ_2_4, value = 40.0)),
            run(radios = listOf(radio24.copy(widthMhz = 40), radio5)),
        )
        assertEquals(listOf(RouterCheckKind.ALL_GOOD), kinds(run(radios = listOf(radio24.copy(widthMhz = 40, isEnabled = false), radio5))))
    }

    @Test
    fun `a fixed 20 MHz on 5 GHz is worth knowing`() {
        assertEquals(
            listOf(RouterCheck(RouterCheckKind.NARROW_5_GHZ_CHANNEL, RouterCheckSeverity.INFO, WifiBand.GHZ_5, value = 20.0)),
            run(radios = listOf(radio24, radio5.copy(widthMhz = 20))),
        )
        assertEquals(listOf(RouterCheckKind.ALL_GOOD), kinds(run(radios = listOf(radio24, radio5.copy(widthMhz = 20, isAutoWidth = true)))))
        assertEquals(listOf(RouterCheckKind.ALL_GOOD), kinds(run(radios = listOf(radio24, radio5.copy(widthMhz = 40)))))
    }

    @Test
    fun `a fixed channel is worth knowing, per band`() {
        assertEquals(
            listOf(RouterCheck(RouterCheckKind.FIXED_CHANNEL, RouterCheckSeverity.INFO, WifiBand.GHZ_2_4, value = 11.0)),
            run(radios = listOf(radio24.copy(channel = 11, isAutoChannel = false), radio5)),
        )
        assertEquals(listOf(RouterCheckKind.ALL_GOOD), kinds(run(radios = listOf(radio24.copy(isAutoChannel = null), radio5))))
        assertEquals(
            listOf(RouterCheckKind.ALL_GOOD),
            kinds(run(radios = listOf(radio24.copy(channel = null, isAutoChannel = false), radio5))),
        )
    }

    @Test
    fun `a 5 GHz DFS channel is worth knowing`() {
        listOf(52, 100, 144).forEach { channel ->
            assertEquals(
                listOf(RouterCheck(RouterCheckKind.DFS_CHANNEL, RouterCheckSeverity.INFO, WifiBand.GHZ_5, value = channel.toDouble())),
                run(radios = listOf(radio24, radio5.copy(channel = channel))),
                "channel $channel",
            )
        }
        listOf(48, 149).forEach { channel ->
            assertEquals(
                listOf(RouterCheckKind.ALL_GOOD),
                kinds(run(radios = listOf(radio24, radio5.copy(channel = channel)))),
                "channel $channel",
            )
        }
    }

    @Test
    fun `turned down power is a warning under half, otherwise worth knowing`() {
        fun power(percent: Int?) = run(radios = listOf(radio24.copy(transmitPowerPercent = percent), radio5))

        assertEquals(
            listOf(RouterCheck(RouterCheckKind.LOW_TRANSMIT_POWER, RouterCheckSeverity.WARNING, WifiBand.GHZ_2_4, 49.0)),
            power(49),
        )
        assertEquals(listOf(RouterCheck(RouterCheckKind.LOW_TRANSMIT_POWER, RouterCheckSeverity.WARNING, WifiBand.GHZ_2_4, 0.0)), power(0))
        assertEquals(listOf(RouterCheck(RouterCheckKind.LOW_TRANSMIT_POWER, RouterCheckSeverity.INFO, WifiBand.GHZ_2_4, 50.0)), power(50))
        assertEquals(listOf(RouterCheck(RouterCheckKind.LOW_TRANSMIT_POWER, RouterCheckSeverity.INFO, WifiBand.GHZ_2_4, 99.0)), power(99))
        assertEquals(listOf(RouterCheckKind.ALL_GOOD), kinds(power(100)))
        assertEquals(listOf(RouterCheckKind.ALL_GOOD), kinds(power(null)))
    }

    @Test
    fun `802,11b left on 2,4 GHz is worth knowing`() {
        assertEquals(
            listOf(RouterCheck(RouterCheckKind.LEGACY_802_11B, RouterCheckSeverity.INFO, WifiBand.GHZ_2_4)),
            run(radios = listOf(radio24.copy(standards = listOf("B", "g", "n")), radio5)),
        )
        assertEquals(listOf(RouterCheckKind.ALL_GOOD), kinds(run(radios = listOf(radio24, radio5.copy(standards = listOf("b"))))))
    }

    @Test
    fun `clients that hear the router weakly are named, weakest first, up to three`() {
        val result = run(
            clients = listOf(
                wifi("Kitchen speaker", -76),
                wifi(null, -90, ip = "192.168.1.50"),
                wifi(null, -85, mac = "AA:BB:CC:00:00:09"),
                wifi("Garden camera", -80),
                wifi("Near phone", -75),
                RouterClient(name = "Cable box", link = RouterClientLink.ETHERNET, rssiDbm = -90),
                wifi("Gone", -95).copy(isActive = false),
                wifi("No signal", null),
            ),
        )

        assertEquals(
            listOf(
                RouterCheck(
                    RouterCheckKind.WEAK_CLIENTS,
                    RouterCheckSeverity.WARNING,
                    value = 4.0,
                    names = listOf("192.168.1.50", "AA:BB:CC:00:00:09", "Garden camera"),
                ),
            ),
            result,
        )
    }

    @Test
    fun `clients close to the router on 2,4 GHz could use 5 GHz`() {
        val clients = listOf(wifi("TV", -55, WifiBand.GHZ_2_4), wifi("Laptop", -40, WifiBand.GHZ_2_4), wifi("Far", -56, WifiBand.GHZ_2_4))

        assertEquals(
            listOf(
                RouterCheck(
                    RouterCheckKind.CLOSE_CLIENTS_ON_2_4_GHZ,
                    RouterCheckSeverity.INFO,
                    WifiBand.GHZ_2_4,
                    2.0,
                    listOf("TV", "Laptop"),
                ),
            ),
            run(clients = clients),
        )
        assertEquals(listOf(RouterCheckKind.ALL_GOOD), kinds(run(radios = listOf(radio24), clients = clients)), "no 5 GHz to move to")
        assertEquals(
            listOf(RouterCheckKind.BAND_5_GHZ_OFF),
            kinds(run(radios = listOf(radio24, radio5.copy(isEnabled = false)), clients = clients)),
        )
    }

    @Test
    fun `thirty devices on Wi-Fi at once are many`() {
        val crowd = List(30) { wifi("Device $it", -60) }

        assertEquals(listOf(RouterCheck(RouterCheckKind.MANY_CLIENTS, RouterCheckSeverity.INFO, value = 30.0)), run(clients = crowd))
        assertEquals(listOf(RouterCheckKind.ALL_GOOD), kinds(run(clients = crowd.drop(1))))
        val cabled = crowd.drop(1) + RouterClient(name = "NAS", link = RouterClientLink.ETHERNET)
        assertEquals(listOf(RouterCheckKind.ALL_GOOD), kinds(run(clients = cabled)), "cabled devices don't share the air")
    }

    @Test
    fun `a month without a restart is worth knowing`() {
        val day = 86_400L

        assertEquals(
            listOf(RouterCheck(RouterCheckKind.LONG_UPTIME, RouterCheckSeverity.INFO, value = 30.0)),
            run(uptimeSeconds = 30 * day),
        )
        assertEquals(
            listOf(RouterCheck(RouterCheckKind.LONG_UPTIME, RouterCheckSeverity.INFO, value = 45.0)),
            run(
                uptimeSeconds =
                    45 * day + 7,
            ),
        )
        assertEquals(listOf(RouterCheckKind.ALL_GOOD), kinds(run(uptimeSeconds = 30 * day - 1)))
    }

    @Test
    fun `findings come most serious first`() {
        val result = run(
            line = RouterLine(isUp = false, opticalRxDbm = -25.0),
            radios = listOf(radio24.copy(widthMhz = 40, isAutoChannel = false), radio5.copy(channel = 100)),
            uptimeSeconds = 40 * 86_400L,
        )

        assertEquals(
            listOf(
                RouterCheckKind.LINE_DOWN,
                RouterCheckKind.OPTICAL_POWER_MARGINAL,
                RouterCheckKind.WIDE_2_4_GHZ_CHANNEL,
                RouterCheckKind.FIXED_CHANNEL,
                RouterCheckKind.DFS_CHANNEL,
                RouterCheckKind.LONG_UPTIME,
            ),
            kinds(result),
        )
        assertEquals(result.map { it.severity }.sortedBy { it.ordinal }, result.map { it.severity })
    }

    @Test
    fun `the sample router has the usual suspects`() {
        val result = checks(sampleRouterSnapshot())

        assertEquals(
            listOf(
                RouterCheckKind.WIDE_2_4_GHZ_CHANNEL,
                RouterCheckKind.WEAK_CLIENTS,
                RouterCheckKind.LEGACY_802_11B,
                RouterCheckKind.DFS_CHANNEL,
                RouterCheckKind.CLOSE_CLIENTS_ON_2_4_GHZ,
            ),
            kinds(result),
        )
        assertTrue(result.none { it.kind == RouterCheckKind.ALL_GOOD })
    }
}
