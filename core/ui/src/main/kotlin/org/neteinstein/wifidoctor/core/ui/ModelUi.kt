package org.neteinstein.wifidoctor.core.ui

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import kotlin.math.absoluteValue
import org.neteinstein.wifidoctor.core.designsystem.theme.WifiDoctorTheme
import org.neteinstein.wifidoctor.core.model.CongestionLevel
import org.neteinstein.wifidoctor.core.model.SignalStrength
import org.neteinstein.wifidoctor.core.model.TipImpact
import org.neteinstein.wifidoctor.core.model.WifiBand
import org.neteinstein.wifidoctor.core.model.WifiNetwork
import org.neteinstein.wifidoctor.core.model.WifiSecurity
import org.neteinstein.wifidoctor.core.model.WifiStandard

@get:StringRes
val WifiBand.labelRes: Int
    get() = when (this) {
        WifiBand.GHZ_2_4 -> R.string.core_ui_band_2_4
        WifiBand.GHZ_5 -> R.string.core_ui_band_5
        WifiBand.GHZ_6 -> R.string.core_ui_band_6
    }

@Composable
@ReadOnlyComposable
fun WifiBand.color(): Color {
    val colors = WifiDoctorTheme.extendedColors
    return when (this) {
        WifiBand.GHZ_2_4 -> colors.band24
        WifiBand.GHZ_5 -> colors.band5
        WifiBand.GHZ_6 -> colors.band6
    }
}

@get:StringRes
val CongestionLevel.labelRes: Int
    get() = when (this) {
        CongestionLevel.NONE -> R.string.core_ui_congestion_none
        CongestionLevel.LOW -> R.string.core_ui_congestion_low
        CongestionLevel.MODERATE -> R.string.core_ui_congestion_moderate
        CongestionLevel.HIGH -> R.string.core_ui_congestion_high
        CongestionLevel.SEVERE -> R.string.core_ui_congestion_severe
    }

@Composable
@ReadOnlyComposable
fun CongestionLevel.color(): Color {
    val colors = WifiDoctorTheme.extendedColors
    return when (this) {
        CongestionLevel.NONE -> colors.congestionNone
        CongestionLevel.LOW -> colors.congestionLow
        CongestionLevel.MODERATE -> colors.congestionModerate
        CongestionLevel.HIGH -> colors.congestionHigh
        CongestionLevel.SEVERE -> colors.congestionSevere
    }
}

/** Colour for a continuous congestion score in `0f..1f`. */
@Composable
@ReadOnlyComposable
fun congestionColor(score: Float, hasNetworks: Boolean = true): Color =
    if (!hasNetworks) CongestionLevel.NONE.color() else CongestionLevel.fromScore(score).coerceAtLeast(CongestionLevel.LOW).color()

@get:StringRes
val SignalStrength.labelRes: Int
    get() = when (this) {
        SignalStrength.EXCELLENT -> R.string.core_ui_signal_excellent
        SignalStrength.GOOD -> R.string.core_ui_signal_good
        SignalStrength.FAIR -> R.string.core_ui_signal_fair
        SignalStrength.WEAK -> R.string.core_ui_signal_weak
        SignalStrength.UNUSABLE -> R.string.core_ui_signal_unusable
    }

@Composable
@ReadOnlyComposable
fun SignalStrength.color(): Color {
    val colors = WifiDoctorTheme.extendedColors
    return when (this) {
        SignalStrength.EXCELLENT -> colors.congestionLow
        SignalStrength.GOOD -> colors.band5
        SignalStrength.FAIR -> colors.congestionModerate
        SignalStrength.WEAK -> colors.congestionHigh
        SignalStrength.UNUSABLE -> colors.congestionSevere
    }
}

@get:StringRes
val WifiSecurity.labelRes: Int
    get() = when (this) {
        WifiSecurity.OPEN -> R.string.core_ui_security_open
        WifiSecurity.OWE -> R.string.core_ui_security_owe
        WifiSecurity.WEP -> R.string.core_ui_security_wep
        WifiSecurity.WPA -> R.string.core_ui_security_wpa
        WifiSecurity.WPA2 -> R.string.core_ui_security_wpa2
        WifiSecurity.WPA3 -> R.string.core_ui_security_wpa3
        WifiSecurity.ENTERPRISE -> R.string.core_ui_security_enterprise
    }

@Composable
fun standardLabel(standard: WifiStandard, band: WifiBand?): String = when {
    standard == WifiStandard.WIFI_6 && band == WifiBand.GHZ_6 -> stringResource(R.string.core_ui_standard_6e)
    standard.generation != null -> stringResource(R.string.core_ui_standard_generation, standard.generation!!)
    standard == WifiStandard.LEGACY -> stringResource(R.string.core_ui_standard_legacy)
    else -> stringResource(R.string.core_ui_standard_unknown)
}

@Composable
fun WifiNetwork.displayName(): String = if (isHidden) stringResource(R.string.core_ui_hidden_network) else ssid

/** Stable colour per access point, so a network keeps its colour across scans and screens. */
@Composable
@ReadOnlyComposable
fun networkColor(bssid: String): Color {
    val palette = WifiDoctorTheme.extendedColors.chartPalette
    return palette[bssid.hashCode().absoluteValue % palette.size]
}

@get:StringRes
val TipImpact.labelRes: Int
    get() = when (this) {
        TipImpact.HIGH -> R.string.core_ui_impact_high
        TipImpact.MEDIUM -> R.string.core_ui_impact_medium
        TipImpact.LOW -> R.string.core_ui_impact_low
    }

@Composable
@ReadOnlyComposable
fun TipImpact.color(): Color {
    val colors = WifiDoctorTheme.extendedColors
    return when (this) {
        TipImpact.HIGH -> colors.congestionSevere
        TipImpact.MEDIUM -> colors.congestionModerate
        TipImpact.LOW -> colors.band5
    }
}
