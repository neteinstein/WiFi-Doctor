package com.neteinstein.wifidoctor.core.ui.component

import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import com.neteinstein.wifidoctor.core.model.OptimizationTip
import com.neteinstein.wifidoctor.core.model.SignalStrength
import com.neteinstein.wifidoctor.core.model.WifiBand
import com.neteinstein.wifidoctor.core.model.WifiChannels
import com.neteinstein.wifidoctor.core.model.WifiNetwork
import com.neteinstein.wifidoctor.core.ui.R
import com.neteinstein.wifidoctor.core.ui.labelRes
import kotlin.math.ceil
import kotlin.math.roundToInt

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
 * Hills grow in with a spring when the band changes and smoothly morph between scans. [overlays] add
 * optional layers (the user's networks, the best channel, the band's layout, suggested moves), each of
 * which fades in and out as it is toggled.
 */
@Composable
fun SpectrumChart(
    band: WifiBand,
    networks: List<WifiNetwork>,
    modifier: Modifier = Modifier,
    highlightedBssid: String? = null,
    overlays: SpectrumOverlays = SpectrumOverlays.NONE,
    chartHeight: Dp = 240.dp,
) {
    val palette = spectrumPalette(networks)
    val labelStyle = MaterialTheme.typography.labelSmall
    val ssidStyle = labelStyle.copy(color = MaterialTheme.colorScheme.onSurface)
    val ownedStyle = ssidStyle.copy(fontWeight = FontWeight.Bold)
    val textMeasurer = rememberTextMeasurer()
    val levels = rememberAnimatedLevels(band, networks)
    val ssidLabels = networks.associate { it.bssid to (it.ssid.ifBlank { "•••" }) }
    val moves = overlays.suggestedMoves.filter { it.network.band == band }
    val alphas = layerAlphas(overlays, networks, moves)
    val dfsLabel = stringResource(R.string.core_ui_spectrum_dfs)
    val description =
        pluralStringResource(R.plurals.core_ui_spectrum_description, networks.size, networks.size, stringResource(band.labelRes))

    Row(modifier = modifier.height(chartHeight).semantics { contentDescription = description }) {
        Canvas(modifier = Modifier.width(Y_AXIS_WIDTH).fillMaxHeight()) {
            drawDbmAxis(textMeasurer, labelStyle.copy(color = palette.axisLabel))
        }
        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxHeight()) {
            val spanMhz = band.spectrum.widthMhz + EDGE_PADDING_MHZ * 2
            val chartWidth = max(maxWidth, (spanMhz * band.minDpPerMhz()).dp)
            val scrollState = rememberScrollState()
            val density = LocalDensity.current
            val focusMhz = focusFrequencyMhz(networks, highlightedBssid, overlays.ownedBssids)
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
                    val geometry = ChartGeometry.forBand(
                        band = band,
                        top = TOP_LABEL_SPACE.toPx(),
                        bottom = size.height - X_AXIS_HEIGHT.toPx(),
                        width = size.width,
                    )
                    drawChannelGuide(
                        geometry,
                        band,
                        palette,
                        alphas.guide,
                        textMeasurer.measure(dfsLabel, labelStyle.copy(fontWeight = FontWeight.Bold)),
                    )
                    drawBestChannel(geometry, band, overlays.bestChannels[band], palette, alphas.best)
                    drawGrid(geometry, palette.grid)
                    drawChannelAxis(geometry, band, textMeasurer, labelStyle.copy(color = palette.axisLabel))
                    drawHills(geometry, networks, levels, palette, highlightedBssid, overlays.ownedBssids, alphas.owned)
                    drawSuggestedMoves(geometry, moves, levels, palette, alphas.moves, alphas.dashPhase)
                    drawSsidLabels(
                        geometry = geometry,
                        networks = networks,
                        levels = levels,
                        labels = ssidLabels,
                        highlightedBssid = highlightedBssid,
                        textMeasurer = textMeasurer,
                        style = ssidStyle,
                        ownedStyle = ownedStyle,
                        ownedBssids = if (alphas.owned > 0f) overlays.ownedBssids else emptySet(),
                        halo = palette.labelHalo,
                    )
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

/** Animated visibility of each overlay layer, shared by the band chart and the overview lanes. */
@Composable
internal fun layerAlphas(overlays: SpectrumOverlays, networks: List<WifiNetwork>, moves: List<OptimizationTip.Move>): LayerAlphas {
    val hasOwned = networks.any { it.bssid in overlays.ownedBssids }
    val owned by animateFloatAsState(if (overlays.isVisible(SpectrumLayer.MY_NETWORKS) && hasOwned) 1f else 0f, label = "ownedLayer")
    val best by animateFloatAsState(if (overlays.isVisible(SpectrumLayer.BEST_CHANNELS)) 1f else 0f, label = "bestLayer")
    val guide by animateFloatAsState(if (overlays.isVisible(SpectrumLayer.CHANNEL_GUIDE)) 1f else 0f, label = "guideLayer")
    val showMoves = overlays.isVisible(SpectrumLayer.SUGGESTED_MOVES) && moves.isNotEmpty()
    val movesAlpha by animateFloatAsState(if (showMoves) 1f else 0f, label = "movesLayer")
    return LayerAlphas(owned = owned, best = best, guide = guide, moves = movesAlpha, dashPhase = rememberDashPhase(animate = showMoves))
}

/** The highlighted network, else the user's strongest, else the strongest: what the user most likely wants to see. */
private fun focusFrequencyMhz(networks: List<WifiNetwork>, highlightedBssid: String?, ownedBssids: Set<String>): Int? = (
    networks.firstOrNull { it.bssid == highlightedBssid }
        ?: networks.filter { it.bssid in ownedBssids }.maxByOrNull { it.rssiDbm }
        ?: networks.maxByOrNull { it.rssiDbm }
    )
    ?.occupiedRanges
    ?.firstOrNull()
    ?.centerMhz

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
