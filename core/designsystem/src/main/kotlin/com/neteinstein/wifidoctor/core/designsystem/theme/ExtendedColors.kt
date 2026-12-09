package com.neteinstein.wifidoctor.core.designsystem.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Semantic colours that Material 3 does not model: Wi-Fi bands, congestion levels and chart series.
 * They are intentionally independent from dynamic colour so data visualisations stay readable.
 */
@Immutable
data class ExtendedColors(
    val band24: Color,
    val band5: Color,
    val band6: Color,
    val congestionNone: Color,
    val congestionLow: Color,
    val congestionModerate: Color,
    val congestionHigh: Color,
    val congestionSevere: Color,
    val chartGrid: Color,
    val chartPalette: List<Color>,
    val heroGradient: List<Color>,
)

internal val LightExtendedColors = ExtendedColors(
    band24 = Color(0xFFE08600),
    band5 = Color(0xFF0088C2),
    band6 = Color(0xFF8E3FD6),
    congestionNone = Color(0xFF7A8A86),
    congestionLow = Color(0xFF1E9E5A),
    congestionModerate = Color(0xFFC79A00),
    congestionHigh = Color(0xFFE5641B),
    congestionSevere = Color(0xFFD32F2F),
    chartGrid = Color(0x1F161D1C),
    chartPalette = listOf(
        Color(0xFF00897B), Color(0xFF3949AB), Color(0xFFD81B60), Color(0xFFF57C00),
        Color(0xFF8E24AA), Color(0xFF00ACC1), Color(0xFF7CB342), Color(0xFFE53935),
        Color(0xFF5E35B1), Color(0xFFFFB300), Color(0xFF1E88E5), Color(0xFF6D4C41),
    ),
    heroGradient = listOf(Color(0xFF006A60), Color(0xFF2F6FB8), Color(0xFF7A4BC4)),
)

internal val DarkExtendedColors = ExtendedColors(
    band24 = Color(0xFFFFC266),
    band5 = Color(0xFF5CCBFF),
    band6 = Color(0xFFCF9BFF),
    congestionNone = Color(0xFF8C9A97),
    congestionLow = Color(0xFF5BE39A),
    congestionModerate = Color(0xFFFFD54F),
    congestionHigh = Color(0xFFFF9E5E),
    congestionSevere = Color(0xFFFF6B6B),
    chartGrid = Color(0x24DDE4E2),
    chartPalette = listOf(
        Color(0xFF4DD0C1), Color(0xFF8C9EFF), Color(0xFFFF6FA5), Color(0xFFFFB74D),
        Color(0xFFCE93D8), Color(0xFF4DD0E1), Color(0xFFAED581), Color(0xFFFF8A80),
        Color(0xFFB39DDB), Color(0xFFFFE082), Color(0xFF64B5F6), Color(0xFFBCAAA4),
    ),
    heroGradient = listOf(Color(0xFF00544B), Color(0xFF1C3F7A), Color(0xFF4A2380)),
)

val LocalExtendedColors = staticCompositionLocalOf { LightExtendedColors }
