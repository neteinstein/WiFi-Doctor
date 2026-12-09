package org.neteinstein.wifidoctor.core.domain.usecase

import org.neteinstein.wifidoctor.core.model.RouterCheck
import org.neteinstein.wifidoctor.core.model.RouterCheckKind
import org.neteinstein.wifidoctor.core.model.RouterCheckSeverity
import org.neteinstein.wifidoctor.core.model.RouterClient
import org.neteinstein.wifidoctor.core.model.RouterClientLink
import org.neteinstein.wifidoctor.core.model.RouterLine
import org.neteinstein.wifidoctor.core.model.RouterRadio
import org.neteinstein.wifidoctor.core.model.RouterSnapshot
import org.neteinstein.wifidoctor.core.model.WifiBand

/**
 * Looks through what the router reported for the usual causes of slow or flaky Wi-Fi (and of a
 * slow line), most serious first. Only what the router actually reported is judged: a field it did
 * not expose never produces a finding.
 */
class GetRouterChecksUseCase {
    operator fun invoke(snapshot: RouterSnapshot): List<RouterCheck> {
        val checks = buildList {
            snapshot.line?.let { addAll(lineChecks(it)) }
            addAll(radioChecks(snapshot.radios))
            addAll(clientChecks(snapshot.activeClients, snapshot.radios))
            snapshot.info.uptimeSeconds?.let { uptime ->
                val days = uptime / SECONDS_PER_DAY
                if (days >=
                    LONG_UPTIME_DAYS
                ) {
                    add(RouterCheck(RouterCheckKind.LONG_UPTIME, RouterCheckSeverity.INFO, value = days.toDouble()))
                }
            }
        }
        return checks.sortedBy { it.severity.ordinal }.ifEmpty { listOf(RouterCheck(RouterCheckKind.ALL_GOOD, RouterCheckSeverity.GOOD)) }
    }

    private fun lineChecks(line: RouterLine): List<RouterCheck> = buildList {
        if (line.isUp == false) add(RouterCheck(RouterCheckKind.LINE_DOWN, RouterCheckSeverity.PROBLEM))
        line.opticalRxDbm?.let { rx ->
            when {
                rx < OPTICAL_RX_MIN_DBM || rx > OPTICAL_RX_MAX_DBM ->
                    add(RouterCheck(RouterCheckKind.OPTICAL_POWER_OUT_OF_RANGE, RouterCheckSeverity.PROBLEM, value = rx))

                rx < OPTICAL_RX_MIN_DBM + OPTICAL_MARGIN_DB ->
                    add(RouterCheck(RouterCheckKind.OPTICAL_POWER_MARGINAL, RouterCheckSeverity.WARNING, value = rx))
            }
        }
        line.downstreamSnrMarginDb?.takeIf { it < DSL_MIN_SNR_MARGIN_DB }?.let {
            add(RouterCheck(RouterCheckKind.DSL_LOW_SNR_MARGIN, RouterCheckSeverity.WARNING, value = it))
        }
    }

    private fun radioChecks(radios: List<RouterRadio>): List<RouterCheck> = buildList {
        val radio24 = radios.firstOrNull { it.band == WifiBand.GHZ_2_4 }
        val radio5 = radios.firstOrNull { it.band == WifiBand.GHZ_5 }
        if (radio5?.isEnabled == false && radio24?.isEnabled != false) {
            add(RouterCheck(RouterCheckKind.BAND_5_GHZ_OFF, RouterCheckSeverity.WARNING, band = WifiBand.GHZ_5))
        }
        radios.filter { it.isEnabled != false }.forEach { radio ->
            val band = radio.band
            val width = radio.widthMhz
            if (band == WifiBand.GHZ_2_4 && width != null && width >= WIDE_2_4_MHZ) {
                add(RouterCheck(RouterCheckKind.WIDE_2_4_GHZ_CHANNEL, RouterCheckSeverity.WARNING, band, value = width.toDouble()))
            }
            if (band == WifiBand.GHZ_5 && width == NARROW_5_MHZ && radio.isAutoWidth != true) {
                add(RouterCheck(RouterCheckKind.NARROW_5_GHZ_CHANNEL, RouterCheckSeverity.INFO, band, value = width.toDouble()))
            }
            val channel = radio.channel
            if (radio.isAutoChannel == false && channel != null) {
                add(RouterCheck(RouterCheckKind.FIXED_CHANNEL, RouterCheckSeverity.INFO, band, value = channel.toDouble()))
            }
            if (band == WifiBand.GHZ_5 && channel != null && channel in DFS_CHANNELS) {
                add(RouterCheck(RouterCheckKind.DFS_CHANNEL, RouterCheckSeverity.INFO, band, value = channel.toDouble()))
            }
            radio.transmitPowerPercent?.takeIf { it in 0 until FULL_POWER_PERCENT }?.let { power ->
                val severity = if (power < LOW_POWER_PERCENT) RouterCheckSeverity.WARNING else RouterCheckSeverity.INFO
                add(RouterCheck(RouterCheckKind.LOW_TRANSMIT_POWER, severity, band, value = power.toDouble()))
            }
            if (band == WifiBand.GHZ_2_4 && radio.standards.any { it.equals(STANDARD_B, ignoreCase = true) }) {
                add(RouterCheck(RouterCheckKind.LEGACY_802_11B, RouterCheckSeverity.INFO, band))
            }
        }
    }

    private fun clientChecks(clients: List<RouterClient>, radios: List<RouterRadio>): List<RouterCheck> = buildList {
        val wifi = clients.filter { it.link == RouterClientLink.WIFI }
        val weak = wifi.filter { client -> client.rssiDbm?.let { it < WEAK_RSSI_DBM } == true }
        if (weak.isNotEmpty()) {
            add(RouterCheck(RouterCheckKind.WEAK_CLIENTS, RouterCheckSeverity.WARNING, value = weak.size.toDouble(), names = weak.labels()))
        }
        val has5GhzOn = radios.any { it.band == WifiBand.GHZ_5 && it.isEnabled != false }
        val close24 = wifi.filter { client -> client.band == WifiBand.GHZ_2_4 && client.rssiDbm?.let { it >= CLOSE_RSSI_DBM } == true }
        if (has5GhzOn && close24.isNotEmpty()) {
            add(
                RouterCheck(
                    RouterCheckKind.CLOSE_CLIENTS_ON_2_4_GHZ,
                    RouterCheckSeverity.INFO,
                    WifiBand.GHZ_2_4,
                    value = close24.size.toDouble(),
                    names = close24.labels(),
                ),
            )
        }
        if (wifi.size >=
            MANY_CLIENTS
        ) {
            add(RouterCheck(RouterCheckKind.MANY_CLIENTS, RouterCheckSeverity.INFO, value = wifi.size.toDouble()))
        }
    }

    /** Up to [MAX_NAMES] names, weakest first, each the best label the router gave. */
    private fun List<RouterClient>.labels(): List<String> = sortedBy { it.rssiDbm ?: 0 }
        .mapNotNull { it.name ?: it.ipAddress ?: it.macAddress }
        .take(MAX_NAMES)

    companion object {
        /**
         * ITU-T G.984.2 class B+ GPON: the ONT receiver must work from -27 dBm (sensitivity) up to
         * -8 dBm (overload). Outside that range errors and drop-outs are expected.
         */
        const val OPTICAL_RX_MIN_DBM = -27.0
        const val OPTICAL_RX_MAX_DBM = -8.0

        /** Within this many dB of the sensitivity limit a dirty connector or a tight bend is enough to lose the link. */
        const val OPTICAL_MARGIN_DB = 3.0

        /** DSL lines are normally trained to a 6 dB target margin; below it they resync or error. */
        const val DSL_MIN_SNR_MARGIN_DB = 6.0

        /** Below "fair" signal (see [org.neteinstein.wifidoctor.core.model.SignalStrength]). */
        const val WEAK_RSSI_DBM = -75

        /** "Excellent" signal: close enough to the router for 5 GHz to be the faster band. */
        const val CLOSE_RSSI_DBM = -55
        const val WIDE_2_4_MHZ = 40
        const val NARROW_5_MHZ = 20
        const val FULL_POWER_PERCENT = 100
        const val LOW_POWER_PERCENT = 50
        const val MANY_CLIENTS = 30
        const val LONG_UPTIME_DAYS = 30
        const val MAX_NAMES = 3
        private const val SECONDS_PER_DAY = 86_400L
        private const val STANDARD_B = "b"

        /** 5 GHz channels where radar detection (DFS) applies in Europe: UNII-2 and UNII-2e. */
        val DFS_CHANNELS = 52..144
    }
}
