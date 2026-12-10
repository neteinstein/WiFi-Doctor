package org.neteinstein.wifidoctor.core.domain.usecase

import kotlin.math.log2
import kotlin.math.roundToInt
import org.neteinstein.wifidoctor.core.model.ActivityReadiness
import org.neteinstein.wifidoctor.core.model.ChannelWidth
import org.neteinstein.wifidoctor.core.model.ConnectedNetwork
import org.neteinstein.wifidoctor.core.model.FrequencyRange
import org.neteinstein.wifidoctor.core.model.NoiseFloor
import org.neteinstein.wifidoctor.core.model.Readiness
import org.neteinstein.wifidoctor.core.model.SignalAssessment
import org.neteinstein.wifidoctor.core.model.SignalInsight
import org.neteinstein.wifidoctor.core.model.WifiActivity
import org.neteinstein.wifidoctor.core.model.WifiBand
import org.neteinstein.wifidoctor.core.model.WifiChannels
import org.neteinstein.wifidoctor.core.model.WifiNetwork
import org.neteinstein.wifidoctor.core.model.WifiStandard

/**
 * Judges a signal where the user stands: its estimated SNR, what it is good enough for (calls and
 * video need -67 dBm, browsing -70 dBm), and what would improve it.
 */
class AssessSignalUseCase {
    /**
     * @param network the access point's scan result, for its channel width and band; `null` when the
     *   scan did not see it.
     * @param networks the whole scan, for neighbours and the same network's other bands.
     * @param connected the connection, when assessing the network the phone is connected to: its link
     *   speed shows whether the signal is being put to good use.
     */
    operator fun invoke(
        rssiDbm: Int,
        network: WifiNetwork?,
        networks: List<WifiNetwork>,
        connected: ConnectedNetwork? = null,
    ): SignalAssessment {
        val width = network?.channelWidth ?: ChannelWidth.MHZ_20
        val noiseFloor = NoiseFloor.estimateDbm(width)
        val snr = rssiDbm - noiseFloor
        val readiness = WifiActivity.entries.map { ActivityReadiness.of(it, rssiDbm, snr) }
        val spectrum = network?.occupiedRanges ?: connected?.let(::primaryRange)?.let(::listOf).orEmpty()
        val bssid = network?.bssid ?: connected?.bssid
        val neighbours = networks.filter { other ->
            !other.bssid.equals(bssid, ignoreCase = true) && spectrum.any(other::overlaps)
        }
        val strongestNeighbour = neighbours.maxByOrNull { it.rssiDbm }
        val linkSpeed = connected?.let { it.rxLinkSpeedMbps ?: it.linkSpeedMbps }
        val expected = connected?.maxLinkSpeedMbps?.let { max ->
            LinkRates.expectedMbps(rssiDbm, width, connected.standard.takeUnless { it == WifiStandard.UNKNOWN } ?: network?.standard, max)
        }
        val insights = buildList {
            val browsingShortfall = WifiActivity.BROWSING.minimumRssiDbm - rssiDbm
            val callsShortfall = WifiActivity.CALLS_AND_VIDEO.minimumRssiDbm - rssiDbm
            when {
                browsingShortfall > 0 -> add(SignalInsight.TooWeakForBrowsing(browsingShortfall))
                callsShortfall > 0 -> add(SignalInsight.TooWeakForCalls(callsShortfall))
            }
            if (linkSpeed != null && expected != null && expected > 0 && linkSpeed < expected * SLOW_LINK_RATIO) {
                add(SignalInsight.SlowLink(linkSpeed, expected))
            }
            strongestNeighbour?.let { neighbour ->
                val margin = rssiDbm - neighbour.rssiDbm
                if (margin < LOUD_NEIGHBOUR_MARGIN_DB) add(SignalInsight.LoudNeighbour(neighbour, margin))
            }
            if (callsShortfall <= 0 && snr < WifiActivity.CALLS_AND_VIDEO.minimumSnrDb) add(SignalInsight.LowSnr(snr))
            fasterBand(network?.band ?: connected?.band, network?.ssid ?: connected?.ssid, networks)?.let(::add)
            if (isEmpty() && readiness.all { it.readiness == Readiness.READY }) add(SignalInsight.Excellent)
        }
        return SignalAssessment(
            rssiDbm = rssiDbm,
            noiseFloorDbm = noiseFloor,
            readiness = readiness,
            insights = insights,
            strongestNeighbourDbm = strongestNeighbour?.rssiDbm,
            sharingNetworks = neighbours.size,
            linkSpeedMbps = linkSpeed,
            expectedLinkSpeedMbps = expected,
        )
    }

    private fun primaryRange(connected: ConnectedNetwork): FrequencyRange? {
        val band = connected.band ?: return null
        val channel = connected.channel ?: return null
        return WifiChannels.channelRange(channel, band)
    }

    /** On 2.4 GHz, the same network's 5 or 6 GHz radio, if it is strong enough for browsing here. */
    private fun fasterBand(band: WifiBand?, ssid: String?, networks: List<WifiNetwork>): SignalInsight.SwitchBand? {
        if (band != WifiBand.GHZ_2_4 || ssid.isNullOrBlank()) return null
        return networks
            .filter { it.ssid == ssid && it.band != WifiBand.GHZ_2_4 && it.rssiDbm >= WifiActivity.BROWSING.minimumRssiDbm }
            .maxByOrNull { it.rssiDbm }
            ?.let { SignalInsight.SwitchBand(it.band, it.rssiDbm) }
    }

    private companion object {
        /** A neighbour within 10 dB is loud enough to win the channel often. */
        const val LOUD_NEIGHBOUR_MARGIN_DB = 10

        /** Below half the expected speed, the link is losing frames. */
        const val SLOW_LINK_RATIO = 0.5
    }
}

/**
 * The link speed a signal should allow: the fastest modulation (MCS) whose minimum receiver
 * sensitivity the signal clears, as a share of the connection's maximum speed. The standard's
 * sensitivities are conservative (real radios do better), so this errs on the slow side.
 */
internal object LinkRates {
    /** Minimum sensitivity per MCS at 20 MHz, dBm (IEEE 802.11ax/be); +3 dB per doubling of width. */
    private val SENSITIVITY_DBM = intArrayOf(-82, -79, -77, -74, -70, -66, -65, -64, -59, -57, -54, -52, -49, -46)

    /** Bits per subcarrier times coding rate, per MCS: data rate up to a constant. */
    private val RELATIVE_RATE = doubleArrayOf(0.5, 1.0, 1.5, 2.0, 3.0, 4.0, 4.5, 5.0, 6.0, 6.667, 7.5, 8.333, 9.0, 10.0)
    private const val DB_PER_WIDTH_DOUBLING = 3

    fun topMcs(standard: WifiStandard?): Int = when (standard) {
        WifiStandard.WIFI_5 -> 9
        WifiStandard.WIFI_6 -> 11
        WifiStandard.WIFI_7 -> 13
        else -> 7
    }

    fun expectedMbps(rssiDbm: Int, width: ChannelWidth, standard: WifiStandard?, maxLinkSpeedMbps: Int): Int {
        val top = topMcs(standard)
        val penalty = (DB_PER_WIDTH_DOUBLING * log2(width.totalWidthMhz / WifiChannels.CHANNEL_WIDTH_20_MHZ.toDouble())).roundToInt()
        val mcs = (top downTo 0).firstOrNull { rssiDbm >= SENSITIVITY_DBM[it] + penalty } ?: return 0
        return (maxLinkSpeedMbps * RELATIVE_RATE[mcs] / RELATIVE_RATE[top]).roundToInt()
    }
}
