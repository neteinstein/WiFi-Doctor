package org.neteinstein.wifidoctor.core.model

import kotlin.math.roundToInt

/**
 * A few seconds of readings of the connection, taken while the phone lies still: the raw material of
 * the interference check and of the appliance test.
 *
 * @property channelUtilization how busy the connected access point heard the channel during the
 *   sample (from its beacon), `0f..1f`, when it reports it.
 * @property stationCount devices connected to that access point, when it reports it.
 * @property coChannelNetworks other networks sharing the connected one's spectrum.
 * @property expectedLinkSpeedMbps what the link should reach at this signal, when known.
 */
data class LinkSample(
    val samples: List<SignalSample>,
    val band: WifiBand? = null,
    val channelUtilization: Float? = null,
    val stationCount: Int? = null,
    val coChannelNetworks: Int = 0,
    val expectedLinkSpeedMbps: Int? = null,
) {
    val averageDbm: Int? get() = samples.takeIf { it.isNotEmpty() }?.map { it.rssiDbm }?.average()?.roundToInt()

    val stabilityDb: Float? get() = samples.map { it.rssiDbm.toFloat() }.standardDeviation()

    /** Median link speed: rate adaptation drops it when frames get lost, interference or not. */
    val medianLinkSpeedMbps: Int?
        get() = samples.mapNotNull { it.linkSpeedMbps }.sorted().takeIf { it.isNotEmpty() }?.let { it[it.size / 2] }

    /** Readings more than [DROP_DB] below the median: brief bursts such as a microwave's. */
    val drops: Int
        get() {
            val median = samples.map { it.rssiDbm }.sorted().takeIf { it.isNotEmpty() }?.let { it[it.size / 2] } ?: return 0
            return samples.count { median - it.rssiDbm >= DROP_DB }
        }

    companion object {
        const val DROP_DB = 8
    }
}

/** Where sampling the link stands. */
sealed interface LinkSampling {
    /** Not connected to Wi-Fi: there is no link to sample. */
    data object NotConnected : LinkSampling

    data class Running(val progress: Float, val samples: List<SignalSample>) : LinkSampling

    data class Done(val sample: LinkSample) : LinkSampling
}

/**
 * A sign that something other than Wi-Fi uses the channel. A phone cannot see non-Wi-Fi radio energy
 * directly (that takes a spectrum analyser), so these are indirect clues, each with a [weight].
 */
sealed interface InterferenceClue {
    val weight: Int

    /** The access point hears the channel busy far more than the [visibleNetworks] around explain. */
    data class BusyChannel(val utilization: Float, val visibleNetworks: Int) : InterferenceClue {
        override val weight: Int get() = if (utilization >= SEVERE_UTILIZATION) 3 else 2

        private companion object {
            const val SEVERE_UTILIZATION = 0.7f
        }
    }

    /** The link runs well below what the signal allows: frames are being lost and resent. */
    data class SlowLink(val linkSpeedMbps: Int, val expectedMbps: Int) : InterferenceClue {
        override val weight: Int get() = 2
    }

    /** The signal wobbles although the phone lies still. */
    data class UnstableSignal(val stabilityDb: Float) : InterferenceClue {
        override val weight: Int get() = 1
    }

    /** Sudden dips that recover, typical of bursty sources such as microwave ovens. */
    data class SignalDrops(val count: Int) : InterferenceClue {
        override val weight: Int get() = 1
    }
}

enum class InterferenceVerdict {
    /** Nothing points at non-Wi-Fi interference. */
    NONE_DETECTED,
    POSSIBLE,
    LIKELY,
}

/** Common non-Wi-Fi sources, and the band they disturb. */
enum class InterferenceSource(val band: WifiBand) {
    MICROWAVE_OVEN(WifiBand.GHZ_2_4),
    BLUETOOTH(WifiBand.GHZ_2_4),
    BABY_MONITOR(WifiBand.GHZ_2_4),
    SMART_HOME(WifiBand.GHZ_2_4),
    CORDLESS_PHONE(WifiBand.GHZ_2_4),
    USB3_AND_CABLES(WifiBand.GHZ_2_4),
    VIDEO_SENDER(WifiBand.GHZ_5),
    CORDLESS_PHONE_5_8(WifiBand.GHZ_5),
    RADAR(WifiBand.GHZ_5),
    ;

    companion object {
        fun on(band: WifiBand): List<InterferenceSource> = entries.filter { it.band == band }
    }
}

/**
 * The result of the interference check on the connected network.
 *
 * @property suspects the usual non-Wi-Fi culprits on [band], to look for around the router.
 */
data class InterferenceReport(
    val band: WifiBand?,
    val verdict: InterferenceVerdict,
    val clues: List<InterferenceClue>,
    val suspects: List<InterferenceSource>,
    val sample: LinkSample,
)

enum class ApplianceImpact {
    NONE,
    SOME,
    STRONG,
}

/**
 * The same link sampled with an appliance off ([baseline]) and on ([withAppliance]): the most direct
 * way a phone can catch a non-Wi-Fi source in the act.
 */
data class ApplianceComparison(
    val baseline: LinkSample,
    val withAppliance: LinkSample,
    val impact: ApplianceImpact,
    /** Change of the median link speed, in percent; negative is slower. */
    val linkSpeedChangePercent: Int?,
    /** Change of the signal's wobble, in dB; positive is less stable. */
    val stabilityChangeDb: Float?,
    /** Change of the channel's busy time, in percentage points. */
    val utilizationChangePoints: Int?,
)
