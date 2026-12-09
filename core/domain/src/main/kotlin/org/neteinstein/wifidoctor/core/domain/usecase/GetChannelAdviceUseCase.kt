package org.neteinstein.wifidoctor.core.domain.usecase

import org.neteinstein.wifidoctor.core.model.CongestionLevel
import org.neteinstein.wifidoctor.core.model.ConnectedNetwork
import org.neteinstein.wifidoctor.core.model.WifiBand
import org.neteinstein.wifidoctor.core.model.WifiNetwork

/** Advice for the network the device is connected to: how busy its channel is and a better alternative. */
data class ChannelAdvice(
    val band: WifiBand,
    val currentChannel: Int,
    val currentCongestion: CongestionLevel,
    /** A noticeably quieter channel on the same band, or `null` if the current one is already a good pick. */
    val suggestedChannel: Int?,
)

class GetChannelAdviceUseCase(private val calculateBandOccupancy: CalculateBandOccupancyUseCase) {
    operator fun invoke(connected: ConnectedNetwork?, networks: List<WifiNetwork>): ChannelAdvice? {
        val band = connected?.band ?: return null
        val channel = connected.channel ?: return null
        // Our own access point should not count as interference against itself.
        val neighbours = networks.filterNot { connected.bssid != null && it.bssid.equals(connected.bssid, ignoreCase = true) }
        val occupancy = calculateBandOccupancy(band, neighbours)
        val current = occupancy.channels.firstOrNull { it.channel == channel }
        val currentCongestion = current?.congestion ?: 0f
        val recommended = occupancy.channels.firstOrNull { it.channel == occupancy.recommendedChannel }
        val suggestion = recommended
            ?.takeIf { it.channel != channel && currentCongestion - it.congestion >= MIN_IMPROVEMENT }
            ?.channel
        return ChannelAdvice(
            band = band,
            currentChannel = channel,
            currentCongestion = current?.level ?: CongestionLevel.NONE,
            suggestedChannel = suggestion,
        )
    }

    private companion object {
        /** Only suggest switching when the gain is meaningful; channel hopping has its own cost. */
        const val MIN_IMPROVEMENT = 0.15f
    }
}
