package org.neteinstein.wifidoctor.core.domain.usecase

import org.neteinstein.wifidoctor.core.model.BandOccupancy
import org.neteinstein.wifidoctor.core.model.ChannelOccupancy
import org.neteinstein.wifidoctor.core.model.CongestionLevel
import org.neteinstein.wifidoctor.core.model.FrequencyRange
import org.neteinstein.wifidoctor.core.model.OccupiedSegment
import org.neteinstein.wifidoctor.core.model.WifiBand
import org.neteinstein.wifidoctor.core.model.WifiChannels
import org.neteinstein.wifidoctor.core.model.WifiNetwork

/**
 * Analyses which frequencies of a band are occupied and how congested each channel is.
 *
 * Each network contributes interference to every 20 MHz channel it overlaps, weighted by the fraction
 * of the channel it covers and by its signal strength (see [Interference]).
 */
class CalculateBandOccupancyUseCase {
    operator fun invoke(band: WifiBand, allNetworks: List<WifiNetwork>): BandOccupancy {
        val networks = allNetworks.filter { it.band == band }
        if (networks.isEmpty()) return BandOccupancy.empty(band)

        val recommendable = WifiChannels.recommendableChannels(band).toSet()
        val channels = WifiChannels.channelsFor(band).map { channel ->
            channelOccupancy(channel, band, networks, isRecommendable = channel in recommendable)
        }
        val segments = occupiedSegments(networks, channels)
        val occupiedMhz = segments.sumOf { it.range.widthMhz }

        val candidates = channels.filter { it.isRecommendable }
        val averageCandidateCongestion = candidates.map { it.congestion }.average().toFloat()

        return BandOccupancy(
            band = band,
            networks = networks.sortedByDescending { it.rssiDbm },
            channels = channels,
            occupiedSegments = segments,
            occupiedFraction = (occupiedMhz.toFloat() / band.spectrum.widthMhz).coerceIn(0f, 1f),
            congestion = CongestionLevel.fromScore(averageCandidateCongestion).coerceAtLeast(CongestionLevel.LOW),
            recommendedChannel = recommendChannel(candidates, band),
            busiestChannel = channels.filter { it.networkCount > 0 }.maxByOrNull { it.congestion }?.channel,
        )
    }

    private fun channelOccupancy(channel: Int, band: WifiBand, networks: List<WifiNetwork>, isRecommendable: Boolean): ChannelOccupancy {
        val range = WifiChannels.channelRange(channel, band)
        val overlapping = networks.filter { it.overlaps(range) }
        return ChannelOccupancy(
            channel = channel,
            range = range,
            networkCount = overlapping.size,
            congestion = Interference.congestion(range, overlapping),
            strongestRssiDbm = overlapping.maxOfOrNull { it.rssiDbm },
            isRecommendable = isRecommendable,
        )
    }

    /**
     * Least congested candidate; ties prefer fewer networks, then non-DFS channels, then lower numbers.
     * Candidates within [EQUIVALENT_CONGESTION] of the quietest count as tied with it, so measurement noise
     * cannot move the recommendation back and forth between two equally quiet channels.
     */
    private fun recommendChannel(candidates: List<ChannelOccupancy>, band: WifiBand): Int? {
        val quietest = candidates.minOfOrNull { it.congestion } ?: return null
        return candidates
            .filter { it.congestion < quietest + EQUIVALENT_CONGESTION }
            .minWith(
                compareBy<ChannelOccupancy> { it.networkCount }
                    .thenBy { WifiChannels.isDfs(it.channel, band) }
                    .thenBy { it.channel },
            ).channel
    }

    /** Merges overlapping network footprints into contiguous occupied slices of spectrum. */
    private fun occupiedSegments(networks: List<WifiNetwork>, channels: List<ChannelOccupancy>): List<OccupiedSegment> {
        val footprints = networks
            .flatMap { network -> network.occupiedRanges.map { range -> range to network } }
            .sortedBy { (range, _) -> range.startMhz }

        val merged = mutableListOf<Pair<FrequencyRange, MutableSet<WifiNetwork>>>()
        footprints.forEach { (range, network) ->
            val last = merged.lastOrNull()
            if (last != null && range.startMhz < last.first.endMhz) {
                val extended = FrequencyRange(last.first.startMhz, maxOf(last.first.endMhz, range.endMhz))
                merged[merged.lastIndex] = extended to last.second.apply { add(network) }
            } else {
                merged += range to mutableSetOf(network)
            }
        }
        return merged.map { (range, members) ->
            OccupiedSegment(
                range = range,
                networkCount = members.size,
                strongestRssiDbm = members.maxOf { it.rssiDbm },
                channels = channels.filter { it.range.overlaps(range) }.map { it.channel },
            )
        }
    }

    private companion object {
        /** Channels whose congestion differs by less than this are considered equivalent. */
        const val EQUIVALENT_CONGESTION = 0.05f
    }
}
