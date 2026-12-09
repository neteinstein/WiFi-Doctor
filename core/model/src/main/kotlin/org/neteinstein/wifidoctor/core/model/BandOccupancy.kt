package org.neteinstein.wifidoctor.core.model

/** How crowded a 20 MHz channel is, derived from every network overlapping it. */
data class ChannelOccupancy(
    val channel: Int,
    val range: FrequencyRange,
    val networkCount: Int,
    /** Signal- and overlap-weighted interference, normalised to `0f..1f`. */
    val congestion: Float,
    val strongestRssiDbm: Int?,
    val isRecommendable: Boolean,
) {
    val level: CongestionLevel get() = if (networkCount == 0) CongestionLevel.NONE else CongestionLevel.fromScore(congestion)
}

/** A contiguous slice of spectrum used by at least one network. */
data class OccupiedSegment(val range: FrequencyRange, val networkCount: Int, val strongestRssiDbm: Int, val channels: List<Int>)

/** Full occupancy analysis of a single band. */
data class BandOccupancy(
    val band: WifiBand,
    val networks: List<WifiNetwork>,
    val channels: List<ChannelOccupancy>,
    val occupiedSegments: List<OccupiedSegment>,
    /** Share of the band's spectrum used by at least one network, `0f..1f`. */
    val occupiedFraction: Float,
    val congestion: CongestionLevel,
    val recommendedChannel: Int?,
    val busiestChannel: Int?,
) {
    val networkCount: Int get() = networks.size

    companion object {
        fun empty(band: WifiBand): BandOccupancy = BandOccupancy(
            band = band,
            networks = emptyList(),
            channels = emptyList(),
            occupiedSegments = emptyList(),
            occupiedFraction = 0f,
            congestion = CongestionLevel.NONE,
            recommendedChannel = null,
            busiestChannel = null,
        )
    }
}

enum class CongestionLevel {
    NONE,
    LOW,
    MODERATE,
    HIGH,
    SEVERE,
    ;

    companion object {
        fun fromScore(score: Float): CongestionLevel = when {
            score <= 0f -> NONE
            score < 0.2f -> LOW
            score < 0.45f -> MODERATE
            score < 0.75f -> HIGH
            else -> SEVERE
        }
    }
}
