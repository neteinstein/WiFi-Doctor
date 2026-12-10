package org.neteinstein.wifidoctor.core.domain.usecase

import org.neteinstein.wifidoctor.core.model.ChannelBlock
import org.neteinstein.wifidoctor.core.model.ChannelChangeReason
import org.neteinstein.wifidoctor.core.model.ChannelWidth
import org.neteinstein.wifidoctor.core.model.CongestionLevel
import org.neteinstein.wifidoctor.core.model.NetworkGroup
import org.neteinstein.wifidoctor.core.model.OptimizationReport
import org.neteinstein.wifidoctor.core.model.OptimizationTip
import org.neteinstein.wifidoctor.core.model.OwnedNetworkReport
import org.neteinstein.wifidoctor.core.model.OwnedNetworks
import org.neteinstein.wifidoctor.core.model.TipImpact
import org.neteinstein.wifidoctor.core.model.WifiBand
import org.neteinstein.wifidoctor.core.model.WifiChannels
import org.neteinstein.wifidoctor.core.model.WifiNetwork
import org.neteinstein.wifidoctor.core.model.WifiSecurity
import org.neteinstein.wifidoctor.core.model.WifiStandard
import org.neteinstein.wifidoctor.core.model.networkKey

/**
 * Works out what the user could change on their own networks to get the most out of the spectrum.
 *
 * Only networks in [OwnedNetworks] are ever the subject of a tip. Every other network is a neighbour whose
 * settings are fixed, so it only counts as interference. The user's access points are planned together,
 * strongest first, and each one sees the others where they will be, so two of them are never sent to the
 * same channel. Access points of one network sharing a channel are a mesh doing so on purpose: they are
 * planned as one.
 */
class GetOptimizationReportUseCase {
    operator fun invoke(networks: List<WifiNetwork>, owned: OwnedNetworks, supportedBands: Set<WifiBand>): OptimizationReport {
        if (owned.isEmpty) return OptimizationReport.EMPTY
        val ownedRadios = networks.filter(owned::isOwned)
        val moves = WifiBand.entries.flatMap { band -> planBand(networks.filter { it.band == band }, owned) }
        val bandTip = enableBandTip(ownedRadios, supportedBands)
        val reports = owned.keys.map { key ->
            val radios = ownedRadios
                .filter { it.networkKey == key }
                .sortedWith(compareBy<WifiNetwork> { it.band }.thenByDescending { it.rssiDbm })
            val group = NetworkGroup(key, radios)
            val tips = moves.filter { it.network.networkKey == key } +
                groupTips(group) +
                listOfNotNull(bandTip?.takeIf { it.network.networkKey == key })
            OwnedNetworkReport(group, tips.sortedBy { it.impact })
        }
        return OptimizationReport(
            reports.sortedWith(
                compareByDescending<OwnedNetworkReport> { it.group.strongestRssiDbm ?: Int.MIN_VALUE }.thenBy { it.group.name.lowercase() },
            ),
        )
    }

    private fun planBand(bandNetworks: List<WifiNetwork>, owned: OwnedNetworks): List<OptimizationTip.Move> {
        val neighbours = bandNetworks.filterNot(owned::isOwned)
        val systems = bandNetworks
            .filter(owned::isOwned)
            .groupBy { Triple(it.networkKey, it.channel, it.channelWidth) }
            .values
            .map { radios -> radios.maxBy { it.rssiDbm } }
            .sortedByDescending { it.rssiDbm }
        // Where each of the user's access points will be: its current spectrum until a tip moves it.
        val placements = systems.map { it.occupiedRanges }.toMutableList()
        return systems.mapIndexedNotNull { index, radio ->
            val otherOwned = systems.indices
                .filter { it != index }
                .map { other -> systems[other].copy(occupiedRanges = placements[other]) }
            planRadio(radio, neighbours, otherOwned)?.also { placements[index] = listOf(it.suggestedRange) }
        }
    }

    private fun planRadio(radio: WifiNetwork, neighbours: List<WifiNetwork>, otherOwned: List<WifiNetwork>): OptimizationTip.Move? {
        val interferers = neighbours + otherOwned
        val currentWidth = radio.channelWidth.totalWidthMhz
        val targetWidth = targetWidth(radio, interferers)
        val best = bestBlock(radio.band, targetWidth, interferers) ?: return null
        val currentCongestion = Interference.congestion(radio.occupiedRanges, interferers)
        val bestCongestion = Interference.congestion(best.range, interferers)

        if (targetWidth != currentWidth) {
            return OptimizationTip.ChangeWidth(
                network = radio,
                impact = widthImpact(radio, targetWidth, neighbours),
                suggestedWidth = ChannelWidth.ofMhz(targetWidth) ?: return null,
                suggestedChannel = best.primaryChannel,
                suggestedRange = best.range,
                currentCongestion = CongestionLevel.fromScore(currentCongestion),
                suggestedCongestion = CongestionLevel.fromScore(bestCongestion),
            )
        }
        if (radio.channel in best.channels) return null

        val currentLevel = CongestionLevel.fromScore(currentCongestion)
        val busyImpact = if (currentLevel >= CongestionLevel.HIGH) TipImpact.HIGH else TipImpact.MEDIUM
        val conflict = otherOwned.firstOrNull { other -> radio.occupiedRanges.any(other::overlaps) }
        val (reason, impact) = when {
            radio.band == WifiBand.GHZ_2_4 && radio.channel !in WifiChannels.NON_OVERLAPPING_2_4_GHZ ->
                ChannelChangeReason.OVERLAPPING_CHANNELS to busyImpact

            conflict != null && !conflict.overlaps(best.range) -> ChannelChangeReason.OWN_INTERFERENCE to TipImpact.HIGH

            currentCongestion - bestCongestion >= MIN_IMPROVEMENT -> ChannelChangeReason.CONGESTION to busyImpact

            radio.isOnDfs() && !best.isDfs && bestCongestion <= currentCongestion + DFS_TOLERANCE ->
                ChannelChangeReason.DFS to
                    TipImpact.LOW

            else -> return null
        }
        return OptimizationTip.ChangeChannel(
            network = radio,
            impact = impact,
            reason = reason,
            suggestedChannel = best.primaryChannel,
            suggestedRange = best.range,
            currentCongestion = currentLevel,
            suggestedCongestion = CongestionLevel.fromScore(bestCongestion),
            conflictingNetwork = conflict.takeIf { reason == ChannelChangeReason.OWN_INTERFERENCE },
        )
    }

    /**
     * 2.4 GHz is always best at 20 MHz. Wider channels are suggested only into clean spectrum, and the
     * widest ones are narrowed when they sit in busy spectrum and a narrower one is clearly quieter.
     */
    private fun targetWidth(radio: WifiNetwork, interferers: List<WifiNetwork>): Int {
        val current = radio.channelWidth.totalWidthMhz
        val bestCongestion = { widthMhz: Int ->
            bestBlock(radio.band, widthMhz, interferers)?.let { Interference.congestion(it.range, interferers) }
        }
        return when (radio.band) {
            WifiBand.GHZ_2_4 -> WifiChannels.CHANNEL_WIDTH_20_MHZ

            WifiBand.GHZ_5 -> when {
                current >= WIDTH_160 && shouldNarrow(bestCongestion(WIDTH_160), bestCongestion(WIDTH_80)) -> WIDTH_80
                current <= WIDTH_40 && radio.standard.supportsWideChannels && isClean(bestCongestion(WIDTH_80)) -> WIDTH_80
                else -> current
            }

            WifiBand.GHZ_6 -> when {
                current >= WIDTH_320 && shouldNarrow(bestCongestion(WIDTH_320), bestCongestion(WIDTH_160)) -> WIDTH_160
                current <= WIDTH_80 && isClean(bestCongestion(WIDTH_160)) -> WIDTH_160
                else -> current
            }
        }
    }

    private fun shouldNarrow(wide: Float?, narrow: Float?): Boolean =
        wide != null && narrow != null && wide >= BUSY_SPECTRUM && wide - narrow >= MIN_NARROWING_IMPROVEMENT

    private fun isClean(congestion: Float?): Boolean = congestion != null && congestion < CLEAN_SPECTRUM

    private fun widthImpact(radio: WifiNetwork, targetWidth: Int, neighbours: List<WifiNetwork>): TipImpact = when {
        targetWidth > radio.channelWidth.totalWidthMhz -> TipImpact.LOW
        radio.band == WifiBand.GHZ_2_4 && neighbours.any { neighbour -> radio.occupiedRanges.any(neighbour::overlaps) } -> TipImpact.HIGH
        else -> TipImpact.MEDIUM
    }

    /**
     * Quietest placement; DFS and the rarely supported channels above 165 lose ties against equally quiet ones.
     *
     * Placements within [EQUIVALENT_SCORE] of the quietest are as good as it, and among those the pick is
     * fixed (fewest drawbacks, then lowest channel) instead of whichever is ahead by a hair: that hair is
     * measurement noise, and following it would flip the tip between two equally good channels on every scan.
     */
    private fun bestBlock(band: WifiBand, widthMhz: Int, interferers: List<WifiNetwork>): ChannelBlock? {
        val scores = WifiChannels.channelBlocks(band, widthMhz).associateWith {
            Interference.congestion(it.range, interferers) + penalty(it)
        }
        val quietest = scores.values.minOrNull() ?: return null
        return scores
            .filterValues { it < quietest + EQUIVALENT_SCORE }
            .keys
            .minWith(compareBy<ChannelBlock> { penalty(it) }.thenBy { it.primaryChannel })
    }

    private fun penalty(block: ChannelBlock): Float {
        val dfs = if (block.isDfs) DFS_PENALTY else 0f
        val unii4 = if (block.band == WifiBand.GHZ_5 && block.channels.last() > LAST_WIDELY_SUPPORTED_5_GHZ_CHANNEL) UNII_4_PENALTY else 0f
        return dfs + unii4
    }

    private fun WifiNetwork.isOnDfs(): Boolean = WifiChannels.channelsFor(band).any { channel ->
        WifiChannels.isDfs(channel, band) && occupiedRanges.any { it.overlaps(WifiChannels.channelRange(channel, band)) }
    }

    private fun groupTips(group: NetworkGroup): List<OptimizationTip> {
        val strongest = group.radios.maxByOrNull { it.rssiDbm } ?: return emptyList()
        return listOfNotNull(
            securityTip(group.radios),
            OptimizationTip.WeakSignal(strongest, TipImpact.MEDIUM).takeIf { strongest.rssiDbm < WEAK_SIGNAL_DBM },
            OptimizationTip.UpgradeRouter(strongest, TipImpact.LOW).takeIf { group.radios.all { it.standard in LEGACY_STANDARDS } },
        )
    }

    private fun securityTip(radios: List<WifiNetwork>): OptimizationTip? {
        val weakest = radios.minBy { SECURITY_STRENGTH.indexOf(it.security) }
        return when (weakest.security) {
            WifiSecurity.OPEN, WifiSecurity.WEP, WifiSecurity.WPA -> OptimizationTip.ImproveSecurity(
                weakest,
                TipImpact.HIGH,
                WifiSecurity.WPA3,
            )

            WifiSecurity.WPA2 ->
                OptimizationTip.ImproveSecurity(weakest, TipImpact.LOW, WifiSecurity.WPA3)
                    .takeIf { radios.any { it.standard in WPA3_CAPABLE_STANDARDS } }

            WifiSecurity.OWE, WifiSecurity.WPA3, WifiSecurity.ENTERPRISE -> null
        }
    }

    /** All of the user's access points are on 2.4 GHz although the device could use the faster 5 GHz band. */
    private fun enableBandTip(ownedRadios: List<WifiNetwork>, supportedBands: Set<WifiBand>): OptimizationTip? {
        if (WifiBand.GHZ_5 !in supportedBands || ownedRadios.any { it.band != WifiBand.GHZ_2_4 }) return null
        val strongest = ownedRadios.maxByOrNull { it.rssiDbm } ?: return null
        return OptimizationTip.EnableBand(strongest, TipImpact.MEDIUM, WifiBand.GHZ_5)
    }

    private val WifiStandard.supportsWideChannels: Boolean get() = this in WIDE_CHANNEL_STANDARDS

    private companion object {
        const val WIDTH_40 = 40
        const val WIDTH_80 = 80
        const val WIDTH_160 = 160
        const val WIDTH_320 = 320

        /** Only suggest switching channel when the gain is meaningful; a switch briefly drops every client. */
        const val MIN_IMPROVEMENT = 0.15f

        /** Halving the width halves peak speed, so narrowing needs a bigger gain than a plain move. */
        const val MIN_NARROWING_IMPROVEMENT = 0.2f

        /** Spectrum this congested makes a very wide channel slower than a narrower, quieter one. */
        const val BUSY_SPECTRUM = 0.45f

        /** Spectrum this quiet can take a wider channel without hurting anyone, the user included. */
        const val CLEAN_SPECTRUM = 0.1f

        const val DFS_PENALTY = 0.05f
        const val DFS_TOLERANCE = 0.05f
        const val UNII_4_PENALTY = 0.15f
        const val LAST_WIDELY_SUPPORTED_5_GHZ_CHANNEL = 165

        /** Placements whose congestion differs by less than this are considered equivalent. */
        const val EQUIVALENT_SCORE = 0.05f

        /** Below this the user is better served by moving the router or adding a mesh node. */
        const val WEAK_SIGNAL_DBM = -75

        val SECURITY_STRENGTH = listOf(
            WifiSecurity.OPEN,
            WifiSecurity.WEP,
            WifiSecurity.WPA,
            WifiSecurity.WPA2,
            WifiSecurity.OWE,
            WifiSecurity.WPA3,
            WifiSecurity.ENTERPRISE,
        )
        val LEGACY_STANDARDS = setOf(WifiStandard.LEGACY, WifiStandard.WIFI_4)
        val WIDE_CHANNEL_STANDARDS = setOf(WifiStandard.WIFI_5, WifiStandard.WIFI_6, WifiStandard.WIFI_7)
        val WPA3_CAPABLE_STANDARDS = setOf(WifiStandard.WIFI_6, WifiStandard.WIFI_7)
    }
}
