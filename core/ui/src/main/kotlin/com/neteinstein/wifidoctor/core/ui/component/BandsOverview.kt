package com.neteinstein.wifidoctor.core.ui.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.neteinstein.wifidoctor.core.designsystem.component.Pill
import com.neteinstein.wifidoctor.core.model.BandOccupancy
import com.neteinstein.wifidoctor.core.model.WifiBand
import com.neteinstein.wifidoctor.core.model.WifiChannels
import com.neteinstein.wifidoctor.core.ui.R
import com.neteinstein.wifidoctor.core.ui.color
import com.neteinstein.wifidoctor.core.ui.labelRes

private val LANE_CHART_HEIGHT = 78.dp
private val LANE_TOP_SPACE = 16.dp
private val LANE_AXIS_HEIGHT = 14.dp

/** Channels labelled under each lane: the landmarks of the band rather than every channel. */
private fun WifiBand.landmarkChannels(): List<Int> = when (this) {
    WifiBand.GHZ_2_4 -> listOf(1, 6, 11)
    WifiBand.GHZ_5 -> listOf(36, 64, 100, 144, 165)
    WifiBand.GHZ_6 -> listOf(1, 69, 133, 197, 233)
}

/**
 * Every band at a glance: one lane per band, each with its whole spectrum, the networks on it as hills
 * and the [overlays] layers. Tapping a lane opens that band.
 */
@Composable
fun BandsOverview(
    occupancies: List<BandOccupancy>,
    onSelectBand: (WifiBand) -> Unit,
    modifier: Modifier = Modifier,
    supportedBands: Set<WifiBand> = WifiBand.entries.toSet(),
    overlays: SpectrumOverlays = SpectrumOverlays.NONE,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        occupancies.forEach { occupancy ->
            BandLane(
                occupancy = occupancy,
                isSupported = occupancy.band in supportedBands,
                overlays = overlays,
                onClick = { onSelectBand(occupancy.band) },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun BandLane(
    occupancy: BandOccupancy,
    isSupported: Boolean,
    overlays: SpectrumOverlays,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val band = occupancy.band
    val bandColor = band.color()
    val networks = occupancy.networks
    val palette = spectrumPalette(networks)
    val levels = rememberAnimatedLevels(band, networks)
    val moves = overlays.suggestedMoves.filter { it.network.band == band }
    val alphas = layerAlphas(overlays, networks, moves)
    val textMeasurer = rememberTextMeasurer()
    val axisStyle = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val ownedStyle = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
    val bandLabel = stringResource(band.labelRes)
    val summary = when {
        !isSupported -> stringResource(R.string.core_ui_overview_unsupported)
        else -> pluralStringResource(R.plurals.core_ui_overview_networks, networks.size, networks.size)
    }
    val description = stringResource(R.string.core_ui_overview_lane_description, bandLabel, summary)

    Surface(
        onClick = onClick,
        modifier = modifier
            .alpha(if (isSupported) 1f else 0.55f)
            .semantics {
                contentDescription = description
                role = Role.Button
            },
        shape = MaterialTheme.shapes.medium,
        color = bandColor.copy(alpha = 0.07f),
        border = BorderStroke(1.dp, bandColor.copy(alpha = 0.3f)),
    ) {
        Column(modifier = Modifier.padding(start = 12.dp, end = 8.dp, top = 10.dp, bottom = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(text = bandLabel, style = MaterialTheme.typography.titleSmall, color = bandColor, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = summary,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                if (isSupported && networks.isNotEmpty()) {
                    Pill(text = stringResource(occupancy.congestion.labelRes), color = occupancy.congestion.color())
                }
                Icon(
                    Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(Modifier.height(4.dp))
            Canvas(modifier = Modifier.fillMaxWidth().height(LANE_CHART_HEIGHT).padding(end = 4.dp)) {
                val geometry = ChartGeometry.forBand(
                    band = band,
                    top = LANE_TOP_SPACE.toPx(),
                    bottom = size.height - LANE_AXIS_HEIGHT.toPx(),
                    width = size.width,
                )
                drawChannelGuide(geometry, band, palette, alphas.guide, dfsLabel = null)
                drawBestChannel(geometry, band, overlays.bestChannels[band], palette, alphas.best)
                drawLine(
                    palette.grid.copy(alpha = palette.grid.alpha * 2),
                    Offset(0f, geometry.bottom),
                    Offset(size.width, geometry.bottom),
                    strokeWidth = 1.dp.toPx(),
                )
                drawLandmarks(geometry, band, textMeasurer, axisStyle)
                drawHills(
                    geometry = geometry,
                    networks = networks,
                    levels = levels,
                    palette = palette,
                    highlightedBssid = null,
                    ownedBssids = overlays.ownedBssids,
                    ownedEmphasis = alphas.owned,
                    baseStroke = 1.4.dp.toPx(),
                )
                drawSuggestedMoves(geometry, moves, levels, palette, alphas.moves, alphas.dashPhase)
                // Only the user's own networks are named here: a lane is too small to label every hill.
                val owned = if (alphas.owned > 0f) networks.filter { it.bssid in overlays.ownedBssids } else emptyList()
                drawSsidLabels(
                    geometry = geometry,
                    networks = owned,
                    levels = levels,
                    labels = owned.associate { it.bssid to it.ssid.ifBlank { "•••" } },
                    highlightedBssid = null,
                    textMeasurer = textMeasurer,
                    style = ownedStyle,
                    ownedStyle = ownedStyle,
                    ownedBssids = overlays.ownedBssids,
                    halo = palette.labelHalo,
                )
            }
        }
    }
}

private fun DrawScope.drawLandmarks(geometry: ChartGeometry, band: WifiBand, textMeasurer: TextMeasurer, style: TextStyle) {
    band.landmarkChannels().forEach { channel ->
        val x = geometry.x(WifiChannels.frequencyFromChannel(channel, band))
        val layout = textMeasurer.measure(channel.toString(), style)
        drawLine(
            style.color.copy(alpha = 0.4f),
            Offset(x, geometry.bottom),
            Offset(x, geometry.bottom + 3.dp.toPx()),
            strokeWidth = 1.dp.toPx(),
        )
        val left = (x - layout.size.width / 2).coerceIn(0f, size.width - layout.size.width)
        drawText(layout, topLeft = Offset(left, geometry.bottom + 2.dp.toPx()))
    }
}
