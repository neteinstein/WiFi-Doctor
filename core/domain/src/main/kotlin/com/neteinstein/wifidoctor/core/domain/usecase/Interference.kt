package com.neteinstein.wifidoctor.core.domain.usecase

import com.neteinstein.wifidoctor.core.model.FrequencyRange
import com.neteinstein.wifidoctor.core.model.SignalStrength
import com.neteinstein.wifidoctor.core.model.WifiNetwork

/**
 * How much the networks around a slice of spectrum would slow down an access point placed on it.
 *
 * Each network contributes in proportion to the share of the slice it covers and to its received signal
 * strength (a -30 dBm neighbour hurts far more than a -90 dBm one). The sum is normalised against
 * [SATURATION_SCORE], the point at which the slice is considered fully saturated.
 */
internal object Interference {
    /** Weighted interference at which spectrum is considered completely saturated. */
    private const val SATURATION_SCORE = 2.5

    /** Even barely audible networks add some contention (they still share airtime). */
    private const val MIN_SIGNAL_WEIGHT = 0.1

    /** Congestion of [range] caused by [interferers], in `0f..1f`. */
    fun congestion(range: FrequencyRange, interferers: List<WifiNetwork>): Float {
        if (range.widthMhz == 0) return 0f
        val score = interferers.sumOf { network ->
            network.overlapMhz(range).toDouble() / range.widthMhz * signalWeight(network.rssiDbm)
        }
        return (score / SATURATION_SCORE).toFloat().coerceIn(0f, 1f)
    }

    /** Congestion of several segments (an 80+80 MHz channel), weighted by their width. */
    fun congestion(ranges: List<FrequencyRange>, interferers: List<WifiNetwork>): Float {
        val totalWidth = ranges.sumOf { it.widthMhz }
        if (totalWidth == 0) return 0f
        return ranges.sumOf { congestion(it, interferers).toDouble() * it.widthMhz }.div(totalWidth).toFloat()
    }

    private fun signalWeight(rssiDbm: Int): Double = SignalStrength.quality(rssiDbm).toDouble().let { it * it + MIN_SIGNAL_WEIGHT }
}
