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

    private const val CHANNEL_NUMBER_STEP = 4
    private const val UNII_3_FIRST_CHANNEL = 149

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

    /**
     * Every way an access point can place a channel of [widthMhz] on [band]: the 20 MHz channels it bonds,
     * aligned as the standard requires, and the primary channel it would announce (a Preferred Scanning
     * Channel on 6 GHz). On 2.4 GHz only 20 MHz on channel 1, 6 or 11 is offered: anything else overlaps.
     */
    fun channelBlocks(band: WifiBand, widthMhz: Int): List<ChannelBlock> {
        if (band == WifiBand.GHZ_2_4) {
            return if (widthMhz == CHANNEL_WIDTH_20_MHZ) NON_OVERLAPPING_2_4_GHZ.map { block(listOf(it), band) } else emptyList()
        }
        val size = widthMhz / CHANNEL_WIDTH_20_MHZ
        if (size < 1) return emptyList()
        return channelsFor(band)
            .groupBy { channel ->
                val base = blockBase(channel, band)
                base to (channel - base) / CHANNEL_NUMBER_STEP / size
            }
            .values
            .filter { it.size == size }
            .map { block(it, band) }
    }

    private fun blockBase(channel: Int, band: WifiBand): Int = when {
        band == WifiBand.GHZ_5 && channel >= UNII_3_FIRST_CHANNEL -> UNII_3_FIRST_CHANNEL
        band == WifiBand.GHZ_5 -> CHANNELS_5_GHZ.first()
        else -> CHANNELS_6_GHZ.first()
    }

    private fun block(channels: List<Int>, band: WifiBand): ChannelBlock {
        val primary = if (band ==
            WifiBand.GHZ_6
        ) {
            channels.firstOrNull { it in PREFERRED_SCANNING_6_GHZ } ?: channels.first()
        } else {
            channels.first()
        }
        val halfChannel = CHANNEL_WIDTH_20_MHZ / 2
        return ChannelBlock(
            band = band,
            channels = channels,
            primaryChannel = primary,
            range = FrequencyRange(
                frequencyFromChannel(channels.first(), band) - halfChannel,
                frequencyFromChannel(channels.last(), band) + halfChannel,
            ),
        )
    }
}

/** 20 MHz channels bonded into one channel, as an access point would configure them. */
data class ChannelBlock(val band: WifiBand, val channels: List<Int>, val primaryChannel: Int, val range: FrequencyRange) {
    val isDfs: Boolean get() = channels.any { WifiChannels.isDfs(it, band) }
}
