package org.neteinstein.wifidoctor.core.model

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

        /**
         * Bluetooth radios transmit far weaker than routers (a phone or earbuds read about -60 dBm at a
         * metre, a router about -40), so their readings are raised by [BLUETOOTH_OFFSET_DB] first.
         */
        fun ofBluetooth(rssiDbm: Int): Proximity = entries.first { rssiDbm + BLUETOOTH_OFFSET_DB >= it.minimumDbm }

        private const val BLUETOOTH_OFFSET_DB = 18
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

/** Readings of the thing being looked for, whatever the radio: what the tracker screen draws. */
interface SignalSeries {
    val readings: List<SignalReading>

    /** The strongest reading since tracking started, even if it left [readings]. */
    val peakDbm: Int?

    /** Whether it is still heard at all. */
    val isInRange: Boolean

    val proximity: Proximity?

    val currentDbm: Int? get() = readings.lastOrNull()?.rssiDbm

    /** The latest readings against the ones just before: a few dB is noise, more is a real change. */
    val trend: SignalTrend get() = readings.trend()
}

internal fun List<SignalReading>.trend(): SignalTrend {
    if (size < 2) return SignalTrend.UNKNOWN
    val recentCount = minOf(TREND_RECENT, size - 1)
    val recent = takeLast(recentCount).map { it.rssiDbm }.average()
    val before = dropLast(recentCount).takeLast(TREND_BASELINE).map { it.rssiDbm }.average()
    return when {
        recent - before >= TREND_THRESHOLD_DB -> SignalTrend.CLOSER
        before - recent >= TREND_THRESHOLD_DB -> SignalTrend.FURTHER
        else -> SignalTrend.STEADY
    }
}

/** Adds [reading] (if any) to the history, keeping the last [SignalTrack.MAX_READINGS]. */
fun List<SignalReading>.plusReading(reading: SignalReading?): List<SignalReading> =
    reading?.let { (this + it).takeLast(SignalTrack.MAX_READINGS) } ?: this

private const val TREND_RECENT = 2
private const val TREND_BASELINE = 3
private const val TREND_THRESHOLD_DB = 3.0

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
    override val readings: List<SignalReading> = emptyList(),
    override val peakDbm: Int? = null,
    override val isInRange: Boolean = true,
) : SignalSeries {
    val ssid: String? get() = network?.ssid?.takeUnless { it.isBlank() } ?: connected?.ssid?.takeUnless { it.isBlank() }

    val band: WifiBand? get() = network?.band ?: connected?.band

    val channel: Int? get() = network?.channel ?: connected?.channel

    override val proximity: Proximity? get() = currentDbm?.let { Proximity.of(it, band) }

    companion object {
        /** Readings kept for the history chart: two minutes when connected, an hour of throttled scans. */
        const val MAX_READINGS = 120
    }
}

/**
 * A Wi-Fi RTT (IEEE 802.11mc / 802.11az) measurement of the distance to an access point: the time
 * a radio frame takes to get there and back, so walls barely affect it, unlike the signal strength.
 */
data class RangeMeasurement(val distanceMeters: Double, val errorMeters: Double, val timeMillis: Long)

/** Whether the tracker can show the distance in metres to the access point it follows. */
sealed interface RangingState {
    /** The phone or the access point cannot measure distances (most home routers cannot). */
    data object Unsupported : RangingState

    /** Both can, but Android needs the "Nearby devices" permission first. */
    data object NeedsPermission : RangingState

    /** Measuring; [latest] is `null` until the access point answers. */
    data class Measuring(val latest: RangeMeasurement?) : RangingState
}
