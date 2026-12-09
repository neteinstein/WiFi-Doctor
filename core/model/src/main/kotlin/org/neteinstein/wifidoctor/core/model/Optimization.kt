package org.neteinstein.wifidoctor.core.model

/** How much acting on a tip matters. Ordered from most to least important. */
enum class TipImpact(val scorePenalty: Int) {
    HIGH(scorePenalty = 20),
    MEDIUM(scorePenalty = 10),
    LOW(scorePenalty = 4),
}

/** Why moving an access point to another channel helps. */
enum class ChannelChangeReason {
    /** Neighbours make the current channel noticeably busier than the suggested one. */
    CONGESTION,

    /** A 2.4 GHz channel other than 1, 6 or 11 overlaps two of the non-overlapping channels at once. */
    OVERLAPPING_CHANNELS,

    /** Two of the user's own access points share spectrum and slow each other down. */
    OWN_INTERFERENCE,

    /** Radar detection can force the access point off a DFS channel; an equally quiet non-DFS one exists. */
    DFS,
}

/**
 * Something the user could change on one of their own networks. Neighbours are never the subject of a
 * tip: their settings are outside the user's control and are treated as fixed.
 */
sealed interface OptimizationTip {
    /** The access point the tip applies to. */
    val network: WifiNetwork
    val impact: TipImpact

    /** A tip that moves the access point to new spectrum, which a chart can preview. */
    sealed interface Move : OptimizationTip {
        val suggestedChannel: Int
        val suggestedWidth: ChannelWidth
        val suggestedRange: FrequencyRange
        val currentCongestion: CongestionLevel
        val suggestedCongestion: CongestionLevel
    }

    data class ChangeChannel(
        override val network: WifiNetwork,
        override val impact: TipImpact,
        val reason: ChannelChangeReason,
        override val suggestedChannel: Int,
        override val suggestedRange: FrequencyRange,
        override val currentCongestion: CongestionLevel,
        override val suggestedCongestion: CongestionLevel,
        /** For [ChannelChangeReason.OWN_INTERFERENCE]: the user's other access point it clashes with. */
        val conflictingNetwork: WifiNetwork? = null,
    ) : Move {
        override val suggestedWidth: ChannelWidth get() = network.channelWidth
    }

    data class ChangeWidth(
        override val network: WifiNetwork,
        override val impact: TipImpact,
        override val suggestedWidth: ChannelWidth,
        override val suggestedChannel: Int,
        override val suggestedRange: FrequencyRange,
        override val currentCongestion: CongestionLevel,
        override val suggestedCongestion: CongestionLevel,
    ) : Move {
        val isWider: Boolean get() = suggestedWidth.totalWidthMhz > network.channelWidth.totalWidthMhz
    }

    data class ImproveSecurity(override val network: WifiNetwork, override val impact: TipImpact, val suggestedSecurity: WifiSecurity) :
        OptimizationTip

    /** The network only broadcasts on slower bands although the device supports [band]. */
    data class EnableBand(override val network: WifiNetwork, override val impact: TipImpact, val band: WifiBand) : OptimizationTip

    /** The network is weak where the user is standing: placement or a mesh node would help more than settings. */
    data class WeakSignal(override val network: WifiNetwork, override val impact: TipImpact) : OptimizationTip

    /** Every access point of the network is Wi-Fi 4 or older. */
    data class UpgradeRouter(override val network: WifiNetwork, override val impact: TipImpact) : OptimizationTip
}

/** One of the user's networks with what could be improved on it. */
data class OwnedNetworkReport(val group: NetworkGroup, val tips: List<OptimizationTip>)

/** Optimisation advice for every network the user owns. */
data class OptimizationReport(val networks: List<OwnedNetworkReport>) {
    /** All tips, most important first. */
    val tips: List<OptimizationTip> get() = networks.flatMap { it.tips }.sortedBy { it.impact }

    val hasOwnedNetworks: Boolean get() = networks.isNotEmpty()

    /** `0..100`; 100 means there is nothing left to improve. */
    val score: Int get() = (MAX_SCORE - tips.sumOf { it.impact.scorePenalty }).coerceIn(0, MAX_SCORE)

    /** Tips that move an access point, for previewing on a spectrum chart. */
    val moves: List<OptimizationTip.Move> get() = tips.filterIsInstance<OptimizationTip.Move>()

    val ownedBssids: Set<String> get() = networks.flatMapTo(mutableSetOf()) { report -> report.group.radios.map { it.bssid } }

    fun tipsFor(bssid: String): List<OptimizationTip> = tips.filter { it.network.bssid.equals(bssid, ignoreCase = true) }

    companion object {
        const val MAX_SCORE = 100

        val EMPTY = OptimizationReport(emptyList())
    }
}
