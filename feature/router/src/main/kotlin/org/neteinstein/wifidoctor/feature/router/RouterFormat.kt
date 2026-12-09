package org.neteinstein.wifidoctor.feature.router

import java.util.Locale

/** A bit rate in the largest unit that keeps it readable. */
internal data class Rate(val unit: RateUnit, val value: String)

internal enum class RateUnit { KBPS, MBPS, GBPS }

internal data class Uptime(val days: Long, val hours: Long, val minutes: Long)

internal object RouterFormat {
    private const val KILO = 1_000L
    private const val MEGA = 1_000_000L
    private const val ONE_DECIMAL_BELOW = 100.0
    private const val SECONDS_PER_MINUTE = 60L
    private const val SECONDS_PER_HOUR = 3_600L
    private const val SECONDS_PER_DAY = 86_400L

    /** 950 → 950 kbit/s; 54_000 → 54 Mbit/s; 1_200 → 1.2 Mbit/s; 2_500_000 → 2.5 Gbit/s. */
    fun rate(kbps: Long): Rate = when {
        kbps >= MEGA -> Rate(RateUnit.GBPS, decimal(kbps.toDouble() / MEGA))
        kbps >= KILO -> Rate(RateUnit.MBPS, decimal(kbps.toDouble() / KILO))
        else -> Rate(RateUnit.KBPS, kbps.toString())
    }

    /** One decimal below 100 when it is not zero ("2.5", "54"), none above ("866"). */
    fun decimal(value: Double, locale: Locale = Locale.getDefault()): String {
        val rounded = Math.round(value * 10) / 10.0
        return if (rounded >= ONE_DECIMAL_BELOW || rounded == Math.rint(rounded)) {
            String.format(locale, "%d", Math.round(rounded))
        } else {
            String.format(locale, "%.1f", rounded)
        }
    }

    /** Always one decimal, as optical and line levels are read: "-18.3", "6.0". */
    fun level(value: Double, locale: Locale = Locale.getDefault()): String = String.format(locale, "%.1f", value)

    fun uptime(seconds: Long): Uptime = Uptime(
        days = seconds / SECONDS_PER_DAY,
        hours = seconds % SECONDS_PER_DAY / SECONDS_PER_HOUR,
        minutes = seconds % SECONDS_PER_HOUR / SECONDS_PER_MINUTE,
    )
}
