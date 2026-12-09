package org.neteinstein.wifidoctor.core.model

import kotlin.math.log10
import kotlin.math.roundToInt

/**
 * What a connection is used for, with the signal it needs. The thresholds follow common Wi-Fi design
 * guidance (Cisco, Aruba, Ekahau): -67 dBm and 25 dB of SNR for calls and video, -70 dBm and 20 dB
 * for general data, -80 dBm and 15 dB just to stay connected.
 */
enum class WifiActivity(val minimumRssiDbm: Int, val minimumSnrDb: Int) {
    CALLS_AND_VIDEO(minimumRssiDbm = -67, minimumSnrDb = 25),
    BROWSING(minimumRssiDbm = -70, minimumSnrDb = 20),
    BASIC(minimumRssiDbm = -80, minimumSnrDb = 15),
}

/** Whether the signal is good enough for one [WifiActivity]. */
enum class Readiness {
    READY,

    /** Within [ActivityReadiness.MARGIN_DB] of what it needs: works, with hiccups. */
    MARGINAL,
    NOT_READY,
}

data class ActivityReadiness(val activity: WifiActivity, val readiness: Readiness) {
    companion object {
        /** How far below a threshold still counts as marginal rather than not ready. */
        const val MARGIN_DB = 5

        fun of(activity: WifiActivity, rssiDbm: Int, snrDb: Int): ActivityReadiness {
            val shortfall = maxOf(activity.minimumRssiDbm - rssiDbm, activity.minimumSnrDb - snrDb)
            val readiness = when {
                shortfall <= 0 -> Readiness.READY
                shortfall <= MARGIN_DB -> Readiness.MARGINAL
                else -> Readiness.NOT_READY
            }
            return ActivityReadiness(activity, readiness)
        }
    }
}

/**
 * The noise a phone's radio hears on an idle channel. Android does not report it to apps, so it is
 * estimated from physics: thermal noise (-174 dBm/Hz) over the channel width plus the noise figure of
 * a typical phone receiver. Wider channels collect more noise: about 3 dB more per doubling.
 */
object NoiseFloor {
    private const val THERMAL_NOISE_DBM_PER_HZ = -174.0
    private const val PHONE_NOISE_FIGURE_DB = 7.0
    private const val HZ_PER_MHZ = 1_000_000.0
    private const val DECIBEL = 10.0

    fun estimateDbm(width: ChannelWidth): Int =
        (THERMAL_NOISE_DBM_PER_HZ + DECIBEL * log10(width.totalWidthMhz * HZ_PER_MHZ) + PHONE_NOISE_FIGURE_DB).roundToInt()
}

/** A tip about the signal where the user stands, most important first. */
sealed interface SignalInsight {
    /** Strong and clean: good for every activity. */
    data object Excellent : SignalInsight

    /** Not enough for calls and video: [shortfallDb] more is needed. */
    data class TooWeakForCalls(val shortfallDb: Int) : SignalInsight

    /** Not even enough for general browsing. */
    data class TooWeakForBrowsing(val shortfallDb: Int) : SignalInsight

    /** The signal is strong but noise is close behind it (wide channel, or a noisy spot). */
    data class LowSnr(val snrDb: Int) : SignalInsight

    /** Another network on the same spectrum is nearly as loud as the user's: they take turns talking. */
    data class LoudNeighbour(val neighbour: WifiNetwork, val marginDb: Int) : SignalInsight

    /** On 2.4 GHz, although the same network's [band] radio is strong enough here and faster. */
    data class SwitchBand(val band: WifiBand, val rssiDbm: Int) : SignalInsight

    /** The link is much slower than this signal should allow: a sign of interference or retries. */
    data class SlowLink(val linkSpeedMbps: Int, val expectedMbps: Int) : SignalInsight
}

/**
 * How good the signal is where the user stands, and what it is good enough for.
 *
 * @property noiseFloorDbm estimated, see [NoiseFloor].
 * @property strongestNeighbourDbm the loudest other network sharing spectrum with this one, if any.
 * @property sharingNetworks how many other networks share that spectrum.
 * @property expectedLinkSpeedMbps what the link should reach at this signal, when the phone reports
 *   the maximum it negotiated.
 */
data class SignalAssessment(
    val rssiDbm: Int,
    val noiseFloorDbm: Int,
    val readiness: List<ActivityReadiness>,
    val insights: List<SignalInsight>,
    val strongestNeighbourDbm: Int? = null,
    val sharingNetworks: Int = 0,
    val linkSpeedMbps: Int? = null,
    val expectedLinkSpeedMbps: Int? = null,
) {
    /** Signal-to-noise ratio, in dB. */
    val snrDb: Int get() = rssiDbm - noiseFloorDbm

    val strength: SignalStrength get() = SignalStrength.fromRssi(rssiDbm)

    /** Signal over the loudest neighbour on the same spectrum, in dB. */
    val neighbourMarginDb: Int? get() = strongestNeighbourDbm?.let { rssiDbm - it }

    fun readinessFor(activity: WifiActivity): Readiness = readiness.first { it.activity == activity }.readiness
}

/** One live reading of the connection: what the signal meter plots. */
data class SignalSample(val timeMillis: Long, val rssiDbm: Int, val snrDb: Int, val linkSpeedMbps: Int? = null)

/**
 * The connection's signal while the user walks around with the meter open.
 *
 * @property network the scan result of the connected access point, when the scan saw it.
 */
data class SignalMeter(
    val connected: ConnectedNetwork,
    val network: WifiNetwork?,
    val assessment: SignalAssessment,
    val samples: List<SignalSample>,
) {
    val minDbm: Int? get() = samples.minOfOrNull { it.rssiDbm }

    val maxDbm: Int? get() = samples.maxOfOrNull { it.rssiDbm }

    val averageDbm: Int? get() = samples.takeIf { it.isNotEmpty() }?.map { it.rssiDbm }?.average()?.roundToInt()

    /** How much the signal wobbles (standard deviation, dB): high while walking, low when still. */
    val stabilityDb: Float? get() = samples.map { it.rssiDbm.toFloat() }.standardDeviation()

    companion object {
        /** Two minutes at one reading a second. */
        const val MAX_SAMPLES = 120
    }
}

/** Population standard deviation, or `null` for fewer than two values. */
fun List<Float>.standardDeviation(): Float? {
    if (size < 2) return null
    val mean = average()
    return kotlin.math.sqrt(sumOf { (it - mean) * (it - mean) } / size).toFloat()
}
