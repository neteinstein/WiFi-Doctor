package com.neteinstein.wifidoctor.core.model

/**
 * Human friendly bucket for an RSSI value (in dBm).
 */
enum class SignalStrength(val minimumDbm: Int, val bars: Int) {
    EXCELLENT(minimumDbm = -55, bars = 4),
    GOOD(minimumDbm = -67, bars = 3),
    FAIR(minimumDbm = -75, bars = 2),
    WEAK(minimumDbm = -85, bars = 1),
    UNUSABLE(minimumDbm = Int.MIN_VALUE, bars = 0),
    ;

    companion object {
        const val MIN_DISPLAY_DBM = -100
        const val MAX_DISPLAY_DBM = -20

        fun fromRssi(rssiDbm: Int): SignalStrength = entries.first { rssiDbm >= it.minimumDbm }

        /** Normalised signal quality in `0f..1f`, useful for gauges and chart heights. */
        fun quality(rssiDbm: Int): Float = ((rssiDbm - MIN_DISPLAY_DBM).toFloat() / (MAX_DISPLAY_DBM - MIN_DISPLAY_DBM)).coerceIn(0f, 1f)
    }
}
