package com.neteinstein.wifidoctor.core.model

/** One reading of the tracked access point's signal strength. */
data class SignalReading(val timeMillis: Long, val rssiDbm: Int)

/** Whether the signal is rising (walking towards the access point) or falling, over the last few readings. */
enum class SignalTrend {
    CLOSER,
    FURTHER,
    STEADY,

    /** Not enough readings yet. */
    UNKNOWN,
}

/**
 * A rough idea of how near the access point is, from its signal. Walls, floors and even the hand holding
 * the phone change the signal a lot, so this is a guide for "warmer / colder", not a distance.
 */
enum class Proximity(val minimumDbm: Int) {
    RIGHT_HERE(minimumDbm = -40),
    VERY_CLOSE(minimumDbm = -50),
    CLOSE(minimumDbm = -60),
    SAME_AREA(minimumDbm = -70),
    FAR(minimumDbm = -80),
    VERY_FAR(minimumDbm = Int.MIN_VALUE),
    ;

    companion object {
        /**
         * Higher frequencies fade faster with distance (free-space loss is ~6.5 dB higher at 5 GHz and
         * ~8 dB at 6 GHz than at 2.4 GHz), so their readings are evened out before bucketing.
         */
        fun of(rssiDbm: Int, band: WifiBand?): Proximity {
            val normalized = rssiDbm + when (band) {
                WifiBand.GHZ_5 -> 6
                WifiBand.GHZ_6 -> 8
                WifiBand.GHZ_2_4, null -> 0
            }
            return entries.first { normalized >= it.minimumDbm }
        }
    }
}

/** Where readings come from, which decides how often they arrive. */
enum class TrackingMode(val scanIntervalMillis: Long?) {
    /** Connected to this access point: Android refreshes its signal every few seconds, no scans needed. */
    CONNECTED(scanIntervalMillis = null),

    /** Scan throttling is off in Developer options: scan back to back. */
    FAST_SCANS(scanIntervalMillis = 3_000L),

    /** Android allows 4 scans every 2 minutes, so one reading every 30 seconds at best. */
    THROTTLED_SCANS(scanIntervalMillis = 30_000L),
}

/**
 * The live signal of one access point ([bssid]) while the user walks around to find it.
 *
 * @property network its latest scan result, for name, band and channel; `null` before the first one.
 * @property connected the connection to it, when the phone is connected to this very access point.
 * @property peakDbm the strongest reading since tracking started, even if it left [readings].
 * @property isInRange whether the latest scan (or the connection) still sees it.
 */
data class SignalTrack(
    val bssid: String,
    val network: WifiNetwork? = null,
    val connected: ConnectedNetwork? = null,
    val readings: List<SignalReading> = emptyList(),
    val peakDbm: Int? = null,
    val isInRange: Boolean = true,
) {
    val ssid: String? get() = network?.ssid?.takeUnless { it.isBlank() } ?: connected?.ssid?.takeUnless { it.isBlank() }

    val band: WifiBand? get() = network?.band ?: connected?.band

    val channel: Int? get() = network?.channel ?: connected?.channel

    val currentDbm: Int? get() = readings.lastOrNull()?.rssiDbm

    val proximity: Proximity? get() = currentDbm?.let { Proximity.of(it, band) }

    /** The latest readings against the ones just before: a few dB is noise, more is a real change. */
    val trend: SignalTrend
        get() {
            if (readings.size < 2) return SignalTrend.UNKNOWN
            val recentCount = minOf(TREND_RECENT, readings.size - 1)
            val recent = readings.takeLast(recentCount).map { it.rssiDbm }.average()
            val before = readings.dropLast(recentCount).takeLast(TREND_BASELINE).map { it.rssiDbm }.average()
            return when {
                recent - before >= TREND_THRESHOLD_DB -> SignalTrend.CLOSER
                before - recent >= TREND_THRESHOLD_DB -> SignalTrend.FURTHER
                else -> SignalTrend.STEADY
            }
        }

    companion object {
        /** Readings kept for the history chart: two minutes when connected, an hour of throttled scans. */
        const val MAX_READINGS = 120
        private const val TREND_RECENT = 2
        private const val TREND_BASELINE = 3
        private const val TREND_THRESHOLD_DB = 3.0
    }
}
