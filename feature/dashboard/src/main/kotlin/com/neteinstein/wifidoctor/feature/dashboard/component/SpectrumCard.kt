package com.neteinstein.wifidoctor.feature.dashboard.component

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.ViewWeek
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.neteinstein.wifidoctor.core.designsystem.component.EmptyState
import com.neteinstein.wifidoctor.core.designsystem.component.SectionHeader
import com.neteinstein.wifidoctor.core.designsystem.component.WifiDoctorCard
import com.neteinstein.wifidoctor.core.designsystem.theme.WifiDoctorMotion
import com.neteinstein.wifidoctor.core.model.WifiBand
import com.neteinstein.wifidoctor.core.model.WifiNetwork
import com.neteinstein.wifidoctor.core.ui.color
import com.neteinstein.wifidoctor.core.ui.component.BandsOverview
import com.neteinstein.wifidoctor.core.ui.component.SpectrumChart
import com.neteinstein.wifidoctor.core.ui.component.SpectrumLayer
import com.neteinstein.wifidoctor.core.ui.component.SpectrumOverlays
import com.neteinstein.wifidoctor.core.ui.displayName
import com.neteinstein.wifidoctor.core.ui.labelRes
import com.neteinstein.wifidoctor.core.ui.networkColor
import com.neteinstein.wifidoctor.feature.dashboard.BandSummary
import com.neteinstein.wifidoctor.feature.dashboard.R

private const val LEGEND_MAX_ITEMS = 8

/**
 * The spectrum, filterable by band: every band at once as stacked lanes, or one band zoomed in as the
 * full hill chart. Layer chips toggle the overlays (your networks, best channel, band layout and
 * suggested moves) on both views.
 */
@Composable
internal fun SpectrumCard(
    bands: List<BandSummary>,
    filter: WifiBand?,
    overlays: SpectrumOverlays,
    onSelectFilter: (WifiBand?) -> Unit,
    onToggleLayer: (SpectrumLayer) -> Unit,
    modifier: Modifier = Modifier,
) {
    WifiDoctorCard(modifier = modifier, contentPadding = 16.dp) {
        SectionHeader(
            title = if (filter == null) {
                stringResource(R.string.dashboard_spectrum_all_title)
            } else {
                stringResource(R.string.dashboard_spectrum_title, stringResource(filter.labelRes))
            },
            subtitle = stringResource(
                if (filter ==
                    null
                ) {
                    R.string.dashboard_spectrum_all_subtitle
                } else {
                    R.string.dashboard_spectrum_subtitle
                },
            ),
        )
        Spacer(Modifier.height(10.dp))
        BandFilterChips(bands = bands, filter = filter, onSelectFilter = onSelectFilter)
        Spacer(Modifier.height(12.dp))
        AnimatedContent(
            targetState = filter,
            transitionSpec = { fadeIn(tween(WifiDoctorMotion.MEDIUM_MILLIS)).togetherWith(fadeOut(tween(WifiDoctorMotion.SHORT_MILLIS))) },
            label = "spectrumFilter",
        ) { target ->
            if (target == null) {
                BandsOverview(
                    occupancies = bands.map { it.occupancy },
                    onSelectBand = onSelectFilter,
                    supportedBands = bands.filter { it.isSupported }.map { it.band }.toSet(),
                    overlays = overlays,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                BandSpectrum(summary = bands.first { it.band == target }, overlays = overlays)
            }
        }
        Spacer(Modifier.height(12.dp))
        LayerChips(overlays = overlays, onToggleLayer = onToggleLayer)
    }
}

@Composable
private fun BandFilterChips(bands: List<BandSummary>, filter: WifiBand?, onSelectFilter: (WifiBand?) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FilterChip(
            selected = filter == null,
            onClick = { onSelectFilter(null) },
            label = { Text(stringResource(R.string.dashboard_filter_all, bands.sumOf { it.occupancy.networkCount })) },
        )
        bands.forEach { summary ->
            val bandColor = summary.band.color()
            FilterChip(
                selected = filter == summary.band,
                onClick = { onSelectFilter(summary.band) },
                label = {
                    Text(
                        stringResource(
                            R.string.dashboard_filter_band,
                            stringResource(summary.band.labelRes),
                            summary.occupancy.networkCount,
                        ),
                    )
                },
                leadingIcon = { Box(Modifier.size(8.dp).background(bandColor, CircleShape)) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = bandColor.copy(alpha = 0.18f),
                    selectedLabelColor = MaterialTheme.colorScheme.onSurface,
                ),
            )
        }
    }
}

@Composable
private fun BandSpectrum(summary: BandSummary, overlays: SpectrumOverlays) {
    val occupancy = summary.occupancy
    if (occupancy.networks.isEmpty()) {
        EmptyState(
            icon = if (summary.isSupported) Icons.Rounded.Celebration else Icons.Rounded.WifiOff,
            title = stringResource(R.string.dashboard_spectrum_empty_title, stringResource(occupancy.band.labelRes)),
            message = stringResource(
                if (summary.isSupported) R.string.dashboard_spectrum_empty_message else R.string.dashboard_spectrum_unsupported_message,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
    } else {
        Column {
            SpectrumChart(band = occupancy.band, networks = occupancy.networks, overlays = overlays, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(12.dp))
            SpectrumLegend(occupancy.networks, overlays.ownedBssids)
        }
    }
}

/** Toggles for the chart overlays; layers that have nothing to show are not offered. */
@Composable
private fun LayerChips(overlays: SpectrumOverlays, onToggleLayer: (SpectrumLayer) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            Icons.Rounded.Layers,
            contentDescription = stringResource(R.string.dashboard_layers),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.size(8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SpectrumLayer.entries.forEach { layer ->
                val available = when (layer) {
                    SpectrumLayer.MY_NETWORKS -> overlays.ownedBssids.isNotEmpty()
                    SpectrumLayer.SUGGESTED_MOVES -> overlays.suggestedMoves.isNotEmpty()
                    SpectrumLayer.BEST_CHANNELS, SpectrumLayer.CHANNEL_GUIDE -> true
                }
                if (available) {
                    FilterChip(
                        selected = overlays.isVisible(layer),
                        onClick = { onToggleLayer(layer) },
                        label = { Text(stringResource(layer.labelRes)) },
                        leadingIcon = {
                            Icon(layer.icon, contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize))
                        },
                    )
                }
            }
        }
    }
}

private val SpectrumLayer.labelRes: Int
    get() = when (this) {
        SpectrumLayer.MY_NETWORKS -> R.string.dashboard_layer_mine
        SpectrumLayer.BEST_CHANNELS -> R.string.dashboard_layer_best
        SpectrumLayer.CHANNEL_GUIDE -> R.string.dashboard_layer_guide
        SpectrumLayer.SUGGESTED_MOVES -> R.string.dashboard_layer_moves
    }

private val SpectrumLayer.icon: ImageVector
    get() = when (this) {
        SpectrumLayer.MY_NETWORKS -> Icons.Rounded.Home
        SpectrumLayer.BEST_CHANNELS -> Icons.Rounded.Star
        SpectrumLayer.CHANNEL_GUIDE -> Icons.Rounded.ViewWeek
        SpectrumLayer.SUGGESTED_MOVES -> Icons.Rounded.AutoFixHigh
    }

@Composable
private fun SpectrumLegend(networks: List<WifiNetwork>, ownedBssids: Set<String>) {
    // The user's own networks first: they are the ones the chart is about.
    val ordered = networks.sortedByDescending { it.bssid in ownedBssids }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        ordered.take(LEGEND_MAX_ITEMS).forEach { network ->
            val owned = network.bssid in ownedBssids
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (owned) {
                    Icon(Icons.Rounded.Home, contentDescription = null, tint = networkColor(network.bssid), modifier = Modifier.size(14.dp))
                } else {
                    Box(Modifier.size(10.dp).background(networkColor(network.bssid), CircleShape))
                }
                Text(
                    text = network.displayName(),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (owned) FontWeight.Bold else null,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 140.dp),
                )
            }
        }
    }
}
