package org.neteinstein.wifidoctor.core.data.mapper

import org.neteinstein.wifidoctor.core.data.source.RawScanResult
import org.neteinstein.wifidoctor.core.model.ChannelWidth
import org.neteinstein.wifidoctor.core.model.FrequencyRange
import org.neteinstein.wifidoctor.core.model.WifiBand
import org.neteinstein.wifidoctor.core.model.WifiChannels
import org.neteinstein.wifidoctor.core.model.WifiNetwork

/** Converts raw scan results into domain [WifiNetwork]s, computing the spectrum each one occupies. */
class ScanResultMapper {
    fun map(raw: RawScanResult, nowMillis: Long): WifiNetwork? {
        val bssid = raw.bssid?.takeIf { it.isNotBlank() } ?: return null
        val band = WifiBand.fromFrequency(raw.frequencyMhz) ?: return null
        val channel = WifiChannels.channelFromFrequency(raw.frequencyMhz) ?: return null
        val width = WifiConstants.channelWidth(raw.channelWidth)

        return WifiNetwork(
            bssid = bssid.lowercase(),
            ssid = SsidDecoder.decode(raw.ssid),
            band = band,
            frequencyMhz = raw.frequencyMhz,
            channel = channel,
            channelWidth = width,
            occupiedRanges = occupiedRanges(raw, width),
            rssiDbm = raw.levelDbm,
            security = SecurityParser.parse(raw.capabilities),
            standard = WifiConstants.wifiStandard(raw.wifiStandard),
            lastSeenMillis = nowMillis - raw.ageMillis,
            supportsRtt = raw.supportsRtt,
            beacon = raw.informationElements.takeIf { it.isNotEmpty() }?.let(BeaconParser::parse),
        )
    }

    /**
     * For channels wider than 20 MHz, `centerFreq0` holds the centre of the whole (first) segment and,
     * for 80+80 MHz, `centerFreq1` the centre of the second one. Some drivers report 0 or bogus
     * values, in which case we fall back to the primary channel frequency.
     */
    private fun occupiedRanges(raw: RawScanResult, width: ChannelWidth): List<FrequencyRange> {
        val primary = raw.frequencyMhz
        val segmentWidth = width.segmentWidthMhz
        fun isValidCenter(center: Int) = center > 0 && kotlin.math.abs(center - primary) < segmentWidth / 2 + 1

        return when (width) {
            ChannelWidth.MHZ_20 -> listOf(FrequencyRange.centeredAt(primary, segmentWidth))

            ChannelWidth.MHZ_80_PLUS_80 -> listOfNotNull(
                FrequencyRange.centeredAt(raw.centerFrequency0Mhz.takeIf(::isValidCenter) ?: primary, segmentWidth),
                raw.centerFrequency1Mhz.takeIf { it > 0 }?.let { FrequencyRange.centeredAt(it, segmentWidth) },
            )

            else -> listOf(FrequencyRange.centeredAt(raw.centerFrequency0Mhz.takeIf(::isValidCenter) ?: primary, segmentWidth))
        }
    }
}
