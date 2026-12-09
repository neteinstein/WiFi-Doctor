package com.neteinstein.wifidoctor.core.model

/**
 * Conversions between IEEE 802.11 channel numbers and centre frequencies.
 */
object WifiChannels {
    const val CHANNEL_WIDTH_20_MHZ = 20

    private const val CHANNEL_SPACING_MHZ = 5
    private const val BASE_2_4_GHZ = 2407
    private const val CHANNEL_14_FREQUENCY = 2484
    private const val BASE_5_GHZ = 5000
    private const val BASE_6_GHZ = 5950
    private const val CHANNEL_2_6_GHZ_FREQUENCY = 5935

    /** Non-overlapping 2.4 GHz channels: the only sensible choices for an access point. */
    val NON_OVERLAPPING_2_4_GHZ = listOf(1, 6, 11)

    /** 6 GHz Preferred Scanning Channels, used by clients for discovery. */
    val PREFERRED_SCANNING_6_GHZ = (5..229 step 16).toList()

    /** 5 GHz channels that do not require Dynamic Frequency Selection (radar detection). */
    val NON_DFS_5_GHZ = listOf(36, 40, 44, 48, 149, 153, 157, 161, 165)

    private val CHANNELS_2_4_GHZ = (1..13).toList()
    private val CHANNELS_5_GHZ = (36..64 step 4) + (100..144 step 4) + (149..177 step 4)
    private val CHANNELS_6_GHZ = (1..233 step 4).toList()

    fun channelFromFrequency(frequencyMhz: Int): Int? = when (WifiBand.fromFrequency(frequencyMhz)) {
        WifiBand.GHZ_2_4 -> when (frequencyMhz) {
            CHANNEL_14_FREQUENCY -> 14
            else -> ((frequencyMhz - BASE_2_4_GHZ) / CHANNEL_SPACING_MHZ).takeIf { it in 1..13 }
        }

        WifiBand.GHZ_5 -> (frequencyMhz - BASE_5_GHZ) / CHANNEL_SPACING_MHZ

        WifiBand.GHZ_6 -> when (frequencyMhz) {
            CHANNEL_2_6_GHZ_FREQUENCY -> 2
            else -> ((frequencyMhz - BASE_6_GHZ) / CHANNEL_SPACING_MHZ).takeIf { it in 1..233 }
        }

        null -> null
    }

    fun frequencyFromChannel(channel: Int, band: WifiBand): Int = when (band) {
        WifiBand.GHZ_2_4 -> if (channel == 14) CHANNEL_14_FREQUENCY else BASE_2_4_GHZ + channel * CHANNEL_SPACING_MHZ
        WifiBand.GHZ_5 -> BASE_5_GHZ + channel * CHANNEL_SPACING_MHZ
        WifiBand.GHZ_6 -> if (channel == 2) CHANNEL_2_6_GHZ_FREQUENCY else BASE_6_GHZ + channel * CHANNEL_SPACING_MHZ
    }

    /** The 20 MHz channels displayed for a band. */
    fun channelsFor(band: WifiBand): List<Int> = when (band) {
        WifiBand.GHZ_2_4 -> CHANNELS_2_4_GHZ
        WifiBand.GHZ_5 -> CHANNELS_5_GHZ
        WifiBand.GHZ_6 -> CHANNELS_6_GHZ
    }

    /** Channels worth recommending to someone configuring an access point. */
    fun recommendableChannels(band: WifiBand): List<Int> = when (band) {
        WifiBand.GHZ_2_4 -> NON_OVERLAPPING_2_4_GHZ
        WifiBand.GHZ_5 -> CHANNELS_5_GHZ
        WifiBand.GHZ_6 -> PREFERRED_SCANNING_6_GHZ
    }

    /** Spectrum used by a single 20 MHz channel. */
    fun channelRange(channel: Int, band: WifiBand): FrequencyRange =
        FrequencyRange.centeredAt(frequencyFromChannel(channel, band), CHANNEL_WIDTH_20_MHZ)

    /** Ranks 5 GHz channels: non-DFS channels are preferred because they never get kicked off by radar. */
    fun isDfs(channel: Int, band: WifiBand): Boolean = band == WifiBand.GHZ_5 && channel !in NON_DFS_5_GHZ
}
