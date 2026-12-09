package org.neteinstein.wifidoctor.core.data.mapper

import org.neteinstein.wifidoctor.core.model.ChannelWidth
import org.neteinstein.wifidoctor.core.model.WifiStandard

/**
 * Mirrors the integer constants of `android.net.wifi.ScanResult` so mapping stays pure Kotlin.
 */
internal object WifiConstants {
    const val CHANNEL_WIDTH_20MHZ = 0
    const val CHANNEL_WIDTH_40MHZ = 1
    const val CHANNEL_WIDTH_80MHZ = 2
    const val CHANNEL_WIDTH_160MHZ = 3
    const val CHANNEL_WIDTH_80MHZ_PLUS_MHZ = 4
    const val CHANNEL_WIDTH_320MHZ = 5

    const val WIFI_STANDARD_UNKNOWN = 0
    const val WIFI_STANDARD_LEGACY = 1
    const val WIFI_STANDARD_11N = 4
    const val WIFI_STANDARD_11AC = 5
    const val WIFI_STANDARD_11AX = 6
    const val WIFI_STANDARD_11AD = 7
    const val WIFI_STANDARD_11BE = 8

    fun channelWidth(value: Int): ChannelWidth = when (value) {
        CHANNEL_WIDTH_40MHZ -> ChannelWidth.MHZ_40
        CHANNEL_WIDTH_80MHZ -> ChannelWidth.MHZ_80
        CHANNEL_WIDTH_160MHZ -> ChannelWidth.MHZ_160
        CHANNEL_WIDTH_80MHZ_PLUS_MHZ -> ChannelWidth.MHZ_80_PLUS_80
        CHANNEL_WIDTH_320MHZ -> ChannelWidth.MHZ_320
        else -> ChannelWidth.MHZ_20
    }

    fun wifiStandard(value: Int): WifiStandard = when (value) {
        WIFI_STANDARD_LEGACY -> WifiStandard.LEGACY
        WIFI_STANDARD_11N -> WifiStandard.WIFI_4
        WIFI_STANDARD_11AC -> WifiStandard.WIFI_5
        WIFI_STANDARD_11AX -> WifiStandard.WIFI_6
        WIFI_STANDARD_11BE -> WifiStandard.WIFI_7
        else -> WifiStandard.UNKNOWN
    }
}
