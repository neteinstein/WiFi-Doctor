package com.neteinstein.wifidoctor.core.ui.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import com.neteinstein.wifidoctor.core.designsystem.theme.WifiDoctorTheme
import com.neteinstein.wifidoctor.core.model.SignalStrength
import com.neteinstein.wifidoctor.core.model.WifiBand
import com.neteinstein.wifidoctor.core.model.WifiChannels
import com.neteinstein.wifidoctor.core.model.WifiNetwork
import com.neteinstein.wifidoctor.core.ui.R
import com.neteinstein.wifidoctor.core.ui.labelRes
import com.neteinstein.wifidoctor.core.ui.networkColor
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

private const val EDGE_PADDING_MHZ = 8
private val Y_AXIS_WIDTH = 34.dp
private val X_AXIS_HEIGHT = 22.dp
private val TOP_LABEL_SPACE = 22.dp
private val MIN_LABEL_SPACING = 30.dp
private val DBM_GRID = (-90..-30 step 10).toList()

/** Density of the horizontal axis per band; wide bands scroll horizontally to stay legible. */
private fun WifiBand.minDpPerMhz(): Float = when (this) {
    WifiBand.GHZ_2_4 -> 0f
    WifiBand.GHZ_5 -> 1.5f
    WifiBand.GHZ_6 -> 1.1f
}

/**
 * The classic Wi-Fi analyser view: every access point is drawn as a "hill" spanning the frequencies it
 * occupies, as tall as its signal is strong. Overlapping hills are interference.
 *
 * Hills grow in with a spring when the band changes and smoothly morph between scans.
 */
@Composable
fun SpectrumChart(
    band: WifiBand,
    networks: List<WifiNetwork>,
    modifier: Modifier = Modifier,
    highlightedBssid: String? = null,
    chartHeight: Dp = 240.dp,
) {
    val colors = SpectrumColors(
        grid = WifiDoctorTheme.extendedColors.chartGrid,
        axisLabel = MaterialTheme.colorScheme.onSurfaceVariant,
        labelHalo = MaterialTheme.colorScheme.surface,
        series = networks.associate { it.bssid to networkColor(it.bssid) },
    )
    val labelStyle = MaterialTheme.typography.labelSmall
    val ssidStyle = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurface)
    val textMeasurer = rememberTextMeasurer()
    val levels = rememberAnimatedLevels(band, networks)
    val ssidLabels = networks.associate { it.bssid to (it.ssid.ifBlank { "•••" }) }
    val description =
        pluralStringResource(R.plurals.core_ui_spectrum_description, networks.size, networks.size, stringResource(band.labelRes))

    Row(modifier = modifier.height(chartHeight).semantics { contentDescription = description }) {
        Canvas(modifier = Modifier.width(Y_AXIS_WIDTH).fillMaxHeight()) {
            drawDbmAxis(textMeasurer, labelStyle.copy(color = colors.axisLabel))
        }
        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxHeight()) {
            val spanMhz = band.spectrum.widthMhz + EDGE_PADDING_MHZ * 2
            val chartWidth = max(maxWidth, (spanMhz * band.minDpPerMhz()).dp)
            val scrollState = rememberScrollState()
            val density = LocalDensity.current
            val focusMhz = focusFrequencyMhz(networks, highlightedBssid)
            // Wide bands scroll: bring the network that matters into view once per band, not on every scan.
            LaunchedEffect(band, highlightedBssid, focusMhz == null) {
                if (focusMhz == null) return@LaunchedEffect
                val chartPx = with(density) { chartWidth.toPx() }
                val viewportPx = with(density) { maxWidth.toPx() }
                val focusPx = (focusMhz - (band.startFrequencyMhz - EDGE_PADDING_MHZ)) * chartPx / spanMhz
                val target = (focusPx - viewportPx / 2).coerceIn(0f, (chartPx - viewportPx).coerceAtLeast(0f))
                scrollState.animateScrollTo(target.roundToInt())
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(scrollState),
                contentAlignment = Alignment.CenterStart,
            ) {
                Canvas(modifier = Modifier.width(chartWidth).fillMaxHeight()) {
                    val geometry = ChartGeometry(this, band)
                    drawGrid(geometry, colors.grid)
                    drawChannelAxis(geometry, band, textMeasurer, labelStyle.copy(color = colors.axisLabel))
                    drawNetworks(geometry, networks, levels, colors, highlightedBssid)
                    drawSsidLabels(geometry, networks, levels, ssidLabels, highlightedBssid, textMeasurer, ssidStyle, colors.labelHalo)
                }
            }
            // Qualified: inside the Row, the unqualified name resolves to the RowScope overload.
            androidx.compose.animation.AnimatedVisibility(
                visible = networks.isEmpty(),
                modifier = Modifier.align(Alignment.Center),
                enter = fadeIn(),
                exit = fadeOut(),
            ) {
                Text(
                    text = stringResource(R.string.core_ui_spectrum_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** The highlighted network, else the strongest one: what the user most likely wants to see. */
private fun focusFrequencyMhz(networks: List<WifiNetwork>, highlightedBssid: String?): Int? =
    (networks.firstOrNull { it.bssid == highlightedBssid } ?: networks.maxByOrNull { it.rssiDbm })
        ?.occupiedRanges
        ?.firstOrNull()
        ?.centerMhz

private data class SpectrumColors(val grid: Color, val axisLabel: Color, val labelHalo: Color, val series: Map<String, Color>)

@Composable
private fun rememberAnimatedLevels(band: WifiBand, networks: List<WifiNetwork>): Map<String, Animatable<Float, AnimationVector1D>> {
    val levels = remember(band) { mutableStateMapOf<String, Animatable<Float, AnimationVector1D>>() }
    LaunchedEffect(band, networks) {
        networks.forEachIndexed { index, network ->
            val target = SignalStrength.quality(network.rssiDbm)
            val animatable = levels.getOrPut(network.bssid) { Animatable(0f) }
            launch {
                // Stagger the very first appearance a little for a "growing" effect.
                if (animatable.value == 0f) kotlinx.coroutines.delay(index.coerceAtMost(12) * 25L)
                animatable.animateTo(target, spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessVeryLow))
            }
        }
    }
    return levels
}

private class ChartGeometry(scope: DrawScope, band: WifiBand) {
    val startMhz = band.startFrequencyMhz - EDGE_PADDING_MHZ
    val endMhz = band.endFrequencyMhz + EDGE_PADDING_MHZ
    val top = with(scope) { TOP_LABEL_SPACE.toPx() }
    val bottom = scope.size.height - with(scope) { X_AXIS_HEIGHT.toPx() }
    val width = scope.size.width
    val pxPerMhz = width / (endMhz - startMhz)

    fun x(frequencyMhz: Int): Float = (frequencyMhz - startMhz) * pxPerMhz

    fun y(level: Float): Float = bottom - (bottom - top) * level.coerceIn(0f, 1f)
}

private fun DrawScope.drawDbmAxis(textMeasurer: TextMeasurer, style: TextStyle) {
    val top = TOP_LABEL_SPACE.toPx()
    val bottom = size.height - X_AXIS_HEIGHT.toPx()
    DBM_GRID.forEach { dbm ->
        val y = bottom - (bottom - top) * SignalStrength.quality(dbm)
        val layout = textMeasurer.measure(dbm.toString(), style)
        drawText(layout, topLeft = Offset(size.width - layout.size.width - 4.dp.toPx(), y - layout.size.height / 2))
    }
}

private fun DrawScope.drawGrid(geometry: ChartGeometry, color: Color) {
    val dash = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 6.dp.toPx()))
    DBM_GRID.forEach { dbm ->
        val y = geometry.y(SignalStrength.quality(dbm))
        drawLine(color, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx(), pathEffect = dash)
    }
    drawLine(
        color.copy(alpha = color.alpha * 2),
        Offset(0f, geometry.bottom),
        Offset(size.width, geometry.bottom),
        strokeWidth = 1.dp.toPx(),
    )
}

private fun DrawScope.drawChannelAxis(geometry: ChartGeometry, band: WifiBand, textMeasurer: TextMeasurer, style: TextStyle) {
    val channels = WifiChannels.channelsFor(band)
    val channelSpacingPx = WifiChannels.CHANNEL_WIDTH_20_MHZ * geometry.pxPerMhz * (if (band == WifiBand.GHZ_2_4) 0.25f else 1f)
    val step = ceil(MIN_LABEL_SPACING.toPx() / channelSpacingPx).toInt().coerceAtLeast(1)
    channels.forEachIndexed { index, channel ->
        val x = geometry.x(WifiChannels.frequencyFromChannel(channel, band))
        drawLine(
            style.color.copy(alpha = 0.4f),
            Offset(x, geometry.bottom),
            Offset(x, geometry.bottom + 3.dp.toPx()),
            strokeWidth = 1.dp.toPx(),
        )
        if (index % step == 0) {
            val layout = textMeasurer.measure(channel.toString(), style)
            drawText(layout, topLeft = Offset(x - layout.size.width / 2, geometry.bottom + 4.dp.toPx()))
        }
    }
}

private fun DrawScope.drawNetworks(
    geometry: ChartGeometry,
    networks: List<WifiNetwork>,
    levels: Map<String, Animatable<Float, AnimationVector1D>>,
    colors: SpectrumColors,
    highlightedBssid: String?,
) {
    // Weakest first so the strongest networks are drawn on top.
    networks.sortedBy { it.rssiDbm }.forEach { network ->
        val level = levels[network.bssid]?.value ?: 0f
        if (level <= 0f) return@forEach
        val dimmed = highlightedBssid != null && highlightedBssid != network.bssid
        val color = colors.series[network.bssid] ?: Color.Gray
        val alpha = if (dimmed) 0.25f else 1f
        network.occupiedRanges.forEach { range ->
            val path = hillPath(geometry.x(range.startMhz), geometry.x(range.endMhz), geometry.y(level), geometry.bottom)
            drawPath(
                path = path,
                brush = Brush.verticalGradient(
                    colors = listOf(color.copy(alpha = 0.45f * alpha), color.copy(alpha = 0.04f * alpha)),
                    startY = geometry.y(level),
                    endY = geometry.bottom,
                ),
            )
            drawPath(
                path = path,
                color = color.copy(alpha = alpha),
                style = Stroke(width = if (network.bssid == highlightedBssid) 3.dp.toPx() else 1.8.dp.toPx()),
            )
        }
    }
}

/** A trapezoid with smooth shoulders, the de-facto visual language of Wi-Fi analysers. */
private fun hillPath(x0: Float, x1: Float, top: Float, bottom: Float): Path = Path().apply {
    val width = x1 - x0
    val shoulder = width * 0.18f
    moveTo(x0, bottom)
    cubicTo(x0 + shoulder * 0.6f, bottom, x0 + shoulder * 0.4f, top, x0 + shoulder * 1.4f, top)
    lineTo(x1 - shoulder * 1.4f, top)
    cubicTo(x1 - shoulder * 0.4f, top, x1 - shoulder * 0.6f, bottom, x1, bottom)
    close()
}

private fun DrawScope.drawSsidLabels(
    geometry: ChartGeometry,
    networks: List<WifiNetwork>,
    levels: Map<String, Animatable<Float, AnimationVector1D>>,
    labels: Map<String, String>,
    highlightedBssid: String?,
    textMeasurer: TextMeasurer,
    style: TextStyle,
    halo: Color,
) {
    val placed = mutableListOf<Rect>()
    val haloStroke = Stroke(width = 3.dp.toPx(), join = StrokeJoin.Round)
    // Strongest networks get first pick of label space; overlapping labels are skipped to stay legible.
    networks.sortedWith(compareByDescending<WifiNetwork> { it.bssid == highlightedBssid }.thenByDescending { it.rssiDbm })
        .forEach { network ->
            val level = levels[network.bssid]?.value ?: return@forEach
            if (level <= 0.02f) return@forEach
            val range = network.occupiedRanges.first()
            val maxWidth = (geometry.x(range.endMhz) - geometry.x(range.startMhz)).coerceAtLeast(48.dp.toPx())
            val layout = textMeasurer.measure(
                text = labels[network.bssid].orEmpty(),
                style = style,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                constraints = androidx.compose.ui.unit.Constraints(maxWidth = maxWidth.toInt()),
            )
            val centerX = geometry.x(range.centerMhz)
            val topLeft = Offset(
                (centerX - layout.size.width / 2).coerceIn(0f, (size.width - layout.size.width).coerceAtLeast(0f)),
                geometry.y(level) - layout.size.height - 2.dp.toPx(),
            )
            val rect = Rect(topLeft, androidx.compose.ui.geometry.Size(layout.size.width.toFloat(), layout.size.height.toFloat()))
            if (placed.none { it.overlaps(rect) }) {
                placed += rect
                val dimmed = highlightedBssid != null && highlightedBssid != network.bssid
                val alpha = if (dimmed) 0.35f else 1f
                // A halo in the card colour keeps the label legible over the hills' outlines.
                drawText(layout, color = halo, topLeft = topLeft, alpha = alpha, drawStyle = haloStroke)
                // Explicit Fill: a null drawStyle keeps the paint's last style, i.e. the halo's stroke.
                drawText(layout, topLeft = topLeft, alpha = alpha, drawStyle = Fill)
            }
        }
}
