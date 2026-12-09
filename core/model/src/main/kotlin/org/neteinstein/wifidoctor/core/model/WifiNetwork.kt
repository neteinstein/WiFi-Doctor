package org.neteinstein.wifidoctor.core.model

/**
 * A single access point (BSSID) seen in a Wi-Fi scan.
 *
 * @property occupiedRanges spectrum used by the access point; two segments for 80+80 MHz channels.
 */
data class WifiNetwork(
    val bssid: String,
    val ssid: String,
    val band: WifiBand,
    val frequencyMhz: Int,
    val channel: Int,
    val channelWidth: ChannelWidth,
    val occupiedRanges: List<FrequencyRange>,
    val rssiDbm: Int,
    val security: WifiSecurity,
    val standard: WifiStandard,
    val lastSeenMillis: Long,
    /** Whether it can measure its distance to the phone (Wi-Fi RTT, IEEE 802.11mc or 802.11az). */
    val supportsRtt: Boolean = false,
    /** What its beacon says about it, decoded; `null` when Android passed no information elements. */
    val beacon: BeaconInfo? = null,
) {
    val isHidden: Boolean get() = ssid.isBlank()

    val signalStrength: SignalStrength get() = SignalStrength.fromRssi(rssiDbm)

    /** Lowest to highest frequency used, spanning both segments of an 80+80 MHz channel. */
    val occupiedSpan: FrequencyRange
        get() = FrequencyRange(
            startMhz = occupiedRanges.minOf { it.startMhz },
            endMhz = occupiedRanges.maxOf { it.endMhz },
        )

    fun overlaps(range: FrequencyRange): Boolean = occupiedRanges.any { it.overlaps(range) }

    fun overlapMhz(range: FrequencyRange): Int = occupiedRanges.sumOf { it.overlapMhz(range) }
}
