package com.neteinstein.wifidoctor.core.ui.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.neteinstein.wifidoctor.core.designsystem.theme.WifiDoctorTheme
import com.neteinstein.wifidoctor.core.model.FrequencyRange
import com.neteinstein.wifidoctor.core.model.OptimizationTip
import com.neteinstein.wifidoctor.core.model.SignalStrength
import com.neteinstein.wifidoctor.core.model.WifiBand
import com.neteinstein.wifidoctor.core.model.WifiChannels
import com.neteinstein.wifidoctor.core.model.WifiNetwork
import com.neteinstein.wifidoctor.core.ui.networkColor
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Spectrum shown either side of a band, so hills at its edges are not cut in half. */
internal const val EDGE_PADDING_MHZ = 8

/** Highest 5 GHz channel shaded as DFS: the channels above 144 never need radar detection. */
private const val LAST_DFS_CHANNEL = 144

/** Optional layers a spectrum chart can draw on top of the networks. */
enum class SpectrumLayer {
    /** The user's own access points stand out; neighbours fade behind them. */
    MY_NETWORKS,

    /** The recommended channel of each band, shaded with a star. */
    BEST_CHANNELS,

    /** The band's layout: channels 1, 6 and 11 on 2.4 GHz, DFS channels on 5 GHz, scanning channels on 6 GHz. */
    CHANNEL_GUIDE,

    /** Where tips suggest moving the user's access points, as dashed "ghost" hills. */
    SUGGESTED_MOVES,
}

/**
 * Data for the optional layers of a spectrum chart, and which of them are [visible]. Keeping the data
 * separate from visibility lets a layer fade out instead of vanishing.
 */
@Immutable
data class SpectrumOverlays(
    val ownedBssids: Set<String> = emptySet(),
    val bestChannels: Map<WifiBand, Int> = emptyMap(),
    val suggestedMoves: List<OptimizationTip.Move> = emptyList(),
    val visible: Set<SpectrumLayer> = emptySet(),
) {
    fun isVisible(layer: SpectrumLayer): Boolean = layer in visible

    companion object {
        val NONE = SpectrumOverlays()
    }
}

internal class ChartGeometry(val startMhz: Int, val endMhz: Int, val top: Float, val bottom: Float, width: Float) {
    val pxPerMhz = width / (endMhz - startMhz)

    fun x(frequencyMhz: Int): Float = (frequencyMhz - startMhz) * pxPerMhz

    fun y(level: Float): Float = bottom - (bottom - top) * level.coerceIn(0f, 1f)

    companion object {
        fun forBand(band: WifiBand, top: Float, bottom: Float, width: Float): ChartGeometry =
            ChartGeometry(band.startFrequencyMhz - EDGE_PADDING_MHZ, band.endFrequencyMhz + EDGE_PADDING_MHZ, top, bottom, width)
    }
}

/** Theme colours of every chart layer, resolved once per composition. */
@Immutable
internal data class SpectrumPalette(
    val grid: Color,
    val axisLabel: Color,
    val labelHalo: Color,
    val guide: Color,
    val dfs: Color,
    val best: Color,
    val series: Map<String, Color>,
) {
    fun colorOf(bssid: String): Color = series[bssid] ?: Color.Gray
}

@Composable
internal fun spectrumPalette(networks: List<WifiNetwork>): SpectrumPalette = SpectrumPalette(
    grid = WifiDoctorTheme.extendedColors.chartGrid,
    axisLabel = MaterialTheme.colorScheme.onSurfaceVariant,
    labelHalo = MaterialTheme.colorScheme.surface,
    guide = MaterialTheme.colorScheme.primary,
    dfs = WifiDoctorTheme.extendedColors.congestionModerate,
    best = WifiDoctorTheme.extendedColors.congestionLow,
    series = networks.associate { it.bssid to networkColor(it.bssid) },
)

/** How much each layer is showing, `0f..1f`, animated by the chart as layers are toggled. */
internal data class LayerAlphas(val owned: Float, val best: Float, val guide: Float, val moves: Float, val dashPhase: Float)

/** Hill heights per BSSID: they grow in with a spring when the band changes and morph between scans. */
@Composable
internal fun rememberAnimatedLevels(band: WifiBand, networks: List<WifiNetwork>): Map<String, Animatable<Float, AnimationVector1D>> {
    val levels = remember(band) { mutableStateMapOf<String, Animatable<Float, AnimationVector1D>>() }
    LaunchedEffect(band, networks) {
        networks.forEachIndexed { index, network ->
            val target = SignalStrength.quality(network.rssiDbm)
            val animatable = levels.getOrPut(network.bssid) { Animatable(0f) }
            launch {
                // Stagger the very first appearance a little for a "growing" effect.
                if (animatable.value == 0f) delay(index.coerceAtMost(MAX_STAGGERED) * STAGGER_MILLIS)
                animatable.animateTo(target, spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessVeryLow))
            }
        }
    }
    return levels
}

private const val MAX_STAGGERED = 12
private const val STAGGER_MILLIS = 25L
private const val DASH_CYCLE_MILLIS = 900

/** "Marching ants" offset for the dashed outlines of suggested moves; static when there is nothing to animate. */
@Composable
internal fun rememberDashPhase(animate: Boolean): Float {
    if (!animate) return 0f
    val phase by rememberInfiniteTransition(label = "dashPhase").animateFloat(
        initialValue = 0f,
        targetValue = DASH_LENGTH_DP + DASH_GAP_DP,
        animationSpec = infiniteRepeatable(tween(DASH_CYCLE_MILLIS, easing = LinearEasing)),
        label = "dashPhase",
    )
    return phase
}

private const val DASH_LENGTH_DP = 6f
private const val DASH_GAP_DP = 4f

/** A trapezoid with smooth shoulders, the de-facto visual language of Wi-Fi analysers. */
internal fun hillPath(x0: Float, x1: Float, top: Float, bottom: Float): Path = Path().apply {
    val width = x1 - x0
    val shoulder = width * 0.18f
    moveTo(x0, bottom)
    cubicTo(x0 + shoulder * 0.6f, bottom, x0 + shoulder * 0.4f, top, x0 + shoulder * 1.4f, top)
    lineTo(x1 - shoulder * 1.4f, top)
    cubicTo(x1 - shoulder * 0.4f, top, x1 - shoulder * 0.6f, bottom, x1, bottom)
    close()
}

private fun starPath(center: Offset, outerRadius: Float): Path = Path().apply {
    val innerRadius = outerRadius * 0.45f
    repeat(STAR_POINTS * 2) { index ->
        val radius = if (index % 2 == 0) outerRadius else innerRadius
        val angle = -PI / 2 + index * PI / STAR_POINTS
        val point = Offset(center.x + (radius * cos(angle)).toFloat(), center.y + (radius * sin(angle)).toFloat())
        if (index == 0) moveTo(point.x, point.y) else lineTo(point.x, point.y)
    }
    close()
}

private const val STAR_POINTS = 5

/** Contiguous runs of 5 GHz DFS channels, as spectrum. */
private val DFS_RANGES: List<FrequencyRange> = WifiChannels.channelsFor(WifiBand.GHZ_5)
    .filter { WifiChannels.isDfs(it, WifiBand.GHZ_5) && it <= LAST_DFS_CHANNEL }
    .fold(mutableListOf<MutableList<Int>>()) { runs, channel ->
        if (runs.lastOrNull()?.last() == channel - 4) runs.last() += channel else runs += mutableListOf(channel)
        runs
    }
    .map { run ->
        FrequencyRange(
            WifiChannels.channelRange(run.first(), WifiBand.GHZ_5).startMhz,
            WifiChannels.channelRange(run.last(), WifiBand.GHZ_5).endMhz,
        )
    }

/**
 * The band's layout behind the hills: the three non-overlapping channels on 2.4 GHz, hatched DFS ranges
 * on 5 GHz (radar can force an access point off them) and Preferred Scanning Channels on 6 GHz.
 */
internal fun DrawScope.drawChannelGuide(
    geometry: ChartGeometry,
    band: WifiBand,
    palette: SpectrumPalette,
    alpha: Float,
    dfsLabel: TextLayoutResult?,
) {
    if (alpha <= 0f) return
    val height = geometry.bottom - geometry.top
    val dash = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx()))
    when (band) {
        WifiBand.GHZ_2_4 -> WifiChannels.NON_OVERLAPPING_2_4_GHZ.forEach { channel ->
            val range = WifiChannels.channelRange(channel, band)
            val left = geometry.x(range.startMhz)
            drawRect(
                color = palette.guide.copy(alpha = 0.08f * alpha),
                topLeft = Offset(left, geometry.top),
                size = Size(geometry.x(range.endMhz) - left, height),
            )
            val center = geometry.x(range.centerMhz)
            drawLine(
                palette.guide.copy(alpha = 0.45f * alpha),
                Offset(center, geometry.top),
                Offset(center, geometry.bottom),
                strokeWidth = 1.dp.toPx(),
                pathEffect = dash,
            )
        }

        WifiBand.GHZ_5 -> DFS_RANGES.forEach { range ->
            val left = geometry.x(range.startMhz)
            val right = geometry.x(range.endMhz)
            drawRect(palette.dfs.copy(alpha = 0.07f * alpha), topLeft = Offset(left, geometry.top), size = Size(right - left, height))
            clipRect(left, geometry.top, right, geometry.bottom) {
                val step = 7.dp.toPx()
                var offset = -height
                while (offset < right - left) {
                    drawLine(
                        palette.dfs.copy(alpha = 0.22f * alpha),
                        Offset(left + offset, geometry.bottom),
                        Offset(left + offset + height, geometry.top),
                        strokeWidth = 1.dp.toPx(),
                    )
                    offset += step
                }
            }
            if (dfsLabel != null && right - left > dfsLabel.size.width + 8.dp.toPx()) {
                drawText(dfsLabel, color = palette.dfs, topLeft = Offset(left + 4.dp.toPx(), geometry.top + 2.dp.toPx()), alpha = alpha)
            }
        }

        WifiBand.GHZ_6 -> WifiChannels.PREFERRED_SCANNING_6_GHZ.forEach { channel ->
            val x = geometry.x(WifiChannels.frequencyFromChannel(channel, band))
            drawLine(
                palette.guide.copy(alpha = 0.35f * alpha),
                Offset(x, geometry.top),
                Offset(x, geometry.bottom),
                strokeWidth = 1.dp.toPx(),
                pathEffect = dash,
            )
            val r = 3.5.dp.toPx()
            val diamond = Path().apply {
                moveTo(x, geometry.bottom - 2 * r)
                lineTo(x + r, geometry.bottom - r)
                lineTo(x, geometry.bottom)
                lineTo(x - r, geometry.bottom - r)
                close()
            }
            drawPath(diamond, palette.guide.copy(alpha = 0.8f * alpha))
        }
    }
}

/** Shades the recommended channel as a glowing column with a star on top. */
internal fun DrawScope.drawBestChannel(geometry: ChartGeometry, band: WifiBand, channel: Int?, palette: SpectrumPalette, alpha: Float) {
    if (channel == null || alpha <= 0f) return
    val range = WifiChannels.channelRange(channel, band)
    val left = geometry.x(range.startMhz)
    val width = (geometry.x(range.endMhz) - left).coerceAtLeast(4.dp.toPx())
    drawRect(
        brush = Brush.verticalGradient(
            listOf(palette.best.copy(alpha = 0.32f * alpha), palette.best.copy(alpha = 0.03f * alpha)),
            startY = geometry.top,
            endY = geometry.bottom,
        ),
        topLeft = Offset(left, geometry.top),
        size = Size(width, geometry.bottom - geometry.top),
    )
    val radius = 6.dp.toPx()
    drawPath(starPath(Offset(left + width / 2, geometry.top - radius - 1.dp.toPx()), radius), palette.best.copy(alpha = alpha))
}

/**
 * The networks as hills, weakest first so the strongest are on top. With [ownedEmphasis] above zero the
 * user's own access points get a thicker outline and a glow while neighbours fade.
 */
internal fun DrawScope.drawHills(
    geometry: ChartGeometry,
    networks: List<WifiNetwork>,
    levels: Map<String, Animatable<Float, AnimationVector1D>>,
    palette: SpectrumPalette,
    highlightedBssid: String?,
    ownedBssids: Set<String>,
    ownedEmphasis: Float,
    baseStroke: Float = 1.8.dp.toPx(),
) {
    networks.sortedBy { it.rssiDbm }.forEach { network ->
        val level = levels[network.bssid]?.value ?: 0f
        if (level <= 0f) return@forEach
        val owned = network.bssid in ownedBssids
        val color = palette.colorOf(network.bssid)
        val dimmedByHighlight = highlightedBssid != null && highlightedBssid != network.bssid
        val dimmedByOwnership = !owned && ownedBssids.isNotEmpty()
        val alpha = when {
            dimmedByHighlight -> 0.25f
            dimmedByOwnership -> 1f - 0.6f * ownedEmphasis
            else -> 1f
        }
        val emphasis = if (owned) ownedEmphasis else 0f
        network.occupiedRanges.forEach { range ->
            val top = geometry.y(level)
            val path = hillPath(geometry.x(range.startMhz), geometry.x(range.endMhz), top, geometry.bottom)
            drawPath(
                path = path,
                brush = Brush.verticalGradient(
                    colors = listOf(color.copy(alpha = (0.45f + 0.2f * emphasis) * alpha), color.copy(alpha = 0.04f * alpha)),
                    startY = top,
                    endY = geometry.bottom,
                ),
            )
            if (emphasis > 0f) {
                drawPath(path, color.copy(alpha = 0.22f * emphasis), style = Stroke(width = baseStroke * 4, join = StrokeJoin.Round))
            }
            val stroke = when {
                network.bssid == highlightedBssid -> baseStroke * 1.7f
                else -> baseStroke * (1f + 0.7f * emphasis)
            }
            drawPath(path = path, color = color.copy(alpha = alpha), style = Stroke(width = stroke, join = StrokeJoin.Round))
        }
    }
}

/**
 * Suggested moves as dashed "ghost" hills where the access point should go, with an arrow from where it
 * is now. The dashes march with [dashPhase] to draw the eye.
 */
internal fun DrawScope.drawSuggestedMoves(
    geometry: ChartGeometry,
    moves: List<OptimizationTip.Move>,
    levels: Map<String, Animatable<Float, AnimationVector1D>>,
    palette: SpectrumPalette,
    alpha: Float,
    dashPhase: Float,
) {
    if (alpha <= 0f) return
    val dashes = PathEffect.dashPathEffect(floatArrayOf(DASH_LENGTH_DP.dp.toPx(), DASH_GAP_DP.dp.toPx()), dashPhase.dp.toPx())
    moves.forEach { move ->
        val level = levels[move.network.bssid]?.value ?: SignalStrength.quality(move.network.rssiDbm)
        if (level <= 0f) return@forEach
        val color = palette.colorOf(move.network.bssid)
        val top = geometry.y(level)
        val ghost = hillPath(geometry.x(move.suggestedRange.startMhz), geometry.x(move.suggestedRange.endMhz), top, geometry.bottom)
        drawPath(ghost, color.copy(alpha = 0.12f * alpha))
        drawPath(
            ghost,
            color.copy(alpha = 0.95f * alpha),
            style = Stroke(width = 2.dp.toPx(), pathEffect = dashes, join = StrokeJoin.Round),
        )

        val from = Offset(geometry.x(move.network.occupiedSpan.centerMhz), top - 3.dp.toPx())
        val to = Offset(geometry.x(move.suggestedRange.centerMhz), top - 3.dp.toPx())
        val distance = abs(to.x - from.x)
        if (distance < 12.dp.toPx()) return@forEach
        val lift = (distance / 3).coerceIn(10.dp.toPx(), 30.dp.toPx())
        val control = Offset((from.x + to.x) / 2, (top - lift).coerceAtLeast(2.dp.toPx()))
        val arc = Path().apply {
            moveTo(from.x, from.y)
            quadraticTo(control.x, control.y, to.x, to.y)
        }
        drawPath(arc, color.copy(alpha = alpha), style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round, pathEffect = dashes))
        val angle = atan2(to.y - control.y, to.x - control.x)
        val head = 7.dp.toPx()
        val arrow = Path().apply {
            moveTo(to.x, to.y)
            lineTo(to.x - head * cos(angle - ARROW_SPREAD), to.y - head * sin(angle - ARROW_SPREAD))
            lineTo(to.x - head * cos(angle + ARROW_SPREAD), to.y - head * sin(angle + ARROW_SPREAD))
            close()
        }
        drawPath(arrow, color.copy(alpha = alpha))
    }
}

private const val ARROW_SPREAD = 0.45f

/**
 * SSID labels above the hills, strongest first; a label that would overlap one already placed is skipped.
 * A halo in the card colour keeps each label legible over the outlines. Own networks use [ownedStyle].
 */
internal fun DrawScope.drawSsidLabels(
    geometry: ChartGeometry,
    networks: List<WifiNetwork>,
    levels: Map<String, Animatable<Float, AnimationVector1D>>,
    labels: Map<String, String>,
    highlightedBssid: String?,
    textMeasurer: TextMeasurer,
    style: TextStyle,
    ownedStyle: TextStyle,
    ownedBssids: Set<String>,
    halo: Color,
) {
    val placed = mutableListOf<Rect>()
    val haloStroke = Stroke(width = 3.dp.toPx(), join = StrokeJoin.Round)
    networks
        .sortedWith(
            compareByDescending<WifiNetwork> { it.bssid == highlightedBssid }
                .thenByDescending { it.bssid in ownedBssids }
                .thenByDescending { it.rssiDbm },
        )
        .forEach { network ->
            val level = levels[network.bssid]?.value ?: return@forEach
            if (level <= 0.02f) return@forEach
            val range = network.occupiedRanges.first()
            val maxWidth = (geometry.x(range.endMhz) - geometry.x(range.startMhz)).coerceAtLeast(48.dp.toPx())
            val layout = textMeasurer.measure(
                text = labels[network.bssid].orEmpty(),
                style = if (network.bssid in ownedBssids) ownedStyle else style,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                constraints = Constraints(maxWidth = maxWidth.toInt()),
            )
            val centerX = geometry.x(range.centerMhz)
            val topLeft = Offset(
                (centerX - layout.size.width / 2).coerceIn(0f, (size.width - layout.size.width).coerceAtLeast(0f)),
                geometry.y(level) - layout.size.height - 2.dp.toPx(),
            )
            val rect = Rect(topLeft, Size(layout.size.width.toFloat(), layout.size.height.toFloat()))
            if (placed.none { it.overlaps(rect) }) {
                placed += rect
                val dimmed = highlightedBssid != null && highlightedBssid != network.bssid
                val alpha = if (dimmed) 0.35f else 1f
                drawText(layout, color = halo, topLeft = topLeft, alpha = alpha, drawStyle = haloStroke)
                // Explicit Fill: a null drawStyle keeps the paint's last style, i.e. the halo's stroke.
                drawText(layout, topLeft = topLeft, alpha = alpha, drawStyle = Fill)
            }
        }
}
