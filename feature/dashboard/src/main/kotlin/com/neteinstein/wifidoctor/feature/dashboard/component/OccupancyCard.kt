package com.neteinstein.wifidoctor.feature.dashboard.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.neteinstein.wifidoctor.core.designsystem.component.Pill
import com.neteinstein.wifidoctor.core.designsystem.component.SectionHeader
import com.neteinstein.wifidoctor.core.designsystem.component.WifiDoctorCard
import com.neteinstein.wifidoctor.core.designsystem.theme.WifiDoctorMotion
import com.neteinstein.wifidoctor.core.designsystem.theme.tabularNumbers
import com.neteinstein.wifidoctor.core.model.BandOccupancy
import com.neteinstein.wifidoctor.core.model.CongestionLevel
import com.neteinstein.wifidoctor.core.model.OccupiedSegment
import com.neteinstein.wifidoctor.core.model.WifiChannels
import com.neteinstein.wifidoctor.core.ui.R as CoreUiR
import com.neteinstein.wifidoctor.core.ui.color
import com.neteinstein.wifidoctor.core.ui.labelRes
import com.neteinstein.wifidoctor.feature.dashboard.R
import kotlin.math.roundToInt

private const val PERCENT = 100

/** Maps how many networks share a slice of spectrum to a congestion colour. */
private fun segmentLevel(networkCount: Int): CongestionLevel = when {
    networkCount <= 1 -> CongestionLevel.LOW
    networkCount == 2 -> CongestionLevel.MODERATE
    networkCount <= 4 -> CongestionLevel.HIGH
    else -> CongestionLevel.SEVERE
}

/**
 * The whole band at a glance: a strip from the lowest to the highest frequency where every
 * occupied slice is painted by how many networks share it, followed by the list of slices.
 */
@Composable
internal fun OccupancyCard(occupancy: BandOccupancy, modifier: Modifier = Modifier) {
    val bandLabel = stringResource(occupancy.band.labelRes)
    WifiDoctorCard(modifier = modifier) {
        SectionHeader(
            title = stringResource(R.string.dashboard_occupied_title),
            subtitle = stringResource(R.string.dashboard_occupied_subtitle, (occupancy.occupiedFraction * PERCENT).roundToInt(), bandLabel),
        )
        Spacer(Modifier.height(16.dp))
        OccupancyStrip(occupancy = occupancy, modifier = Modifier.fillMaxWidth().height(56.dp))
        Row(Modifier.fillMaxWidth()) {
            Text(
                text = stringResource(CoreUiR.string.core_ui_mhz, occupancy.band.startFrequencyMhz),
                style = MaterialTheme.typography.labelSmall.tabularNumbers,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = stringResource(CoreUiR.string.core_ui_mhz, occupancy.band.endFrequencyMhz),
                style = MaterialTheme.typography.labelSmall.tabularNumbers,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (occupancy.occupiedSegments.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                occupancy.occupiedSegments.forEachIndexed { index, segment ->
                    if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                    SegmentRow(segment)
                }
            }
        }
    }
}

@Composable
private fun SegmentRow(segment: OccupiedSegment) {
    val level = segmentLevel(segment.networkCount)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(CoreUiR.string.core_ui_frequency_range, segment.range.startMhz, segment.range.endMhz),
                style = MaterialTheme.typography.titleSmall.tabularNumbers,
            )
            if (segment.channels.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.dashboard_segment_channels, segment.channels.channelSummary()),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Pill(
            text = pluralStringResource(R.plurals.dashboard_segment_networks, segment.networkCount, segment.networkCount),
            color = level.color(),
        )
    }
}

private fun List<Int>.channelSummary(): String = if (size <= 2) joinToString(", ") else "${first()}–${last()}"

@Composable
private fun OccupancyStrip(occupancy: BandOccupancy, modifier: Modifier = Modifier) {
    val reveal = remember(occupancy.band) { Animatable(0f) }
    LaunchedEffect(occupancy.band) {
        reveal.animateTo(1f, tween(WifiDoctorMotion.LONG_MILLIS, easing = WifiDoctorMotion.EmphasizedDecelerate))
    }
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    val tick = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
    val marker = MaterialTheme.colorScheme.primary
    val segmentColors = occupancy.occupiedSegments.map { segmentLevel(it.networkCount).color() }
    val band = occupancy.band
    val recommendedFrequency = occupancy.recommendedChannel?.let { WifiChannels.frequencyFromChannel(it, band) }

    Canvas(modifier = modifier.clipToBounds()) {
        val markerSpace = 10.dp.toPx()
        val stripTop = markerSpace
        val stripHeight = size.height - markerSpace
        val radius = CornerRadius(10.dp.toPx())
        val pxPerMhz = size.width / band.spectrum.widthMhz
        fun x(mhz: Int) = (mhz - band.startFrequencyMhz) * pxPerMhz

        drawRoundRect(color = track, topLeft = Offset(0f, stripTop), size = Size(size.width, stripHeight), cornerRadius = radius)
        clipRect(right = size.width * reveal.value) {
            occupancy.occupiedSegments.forEachIndexed { index, segment ->
                val left = x(segment.range.startMhz).coerceAtLeast(0f)
                val right = x(segment.range.endMhz).coerceAtMost(size.width)
                drawRoundRect(
                    color = segmentColors[index].copy(alpha = 0.85f),
                    topLeft = Offset(left, stripTop),
                    size = Size((right - left).coerceAtLeast(2f), stripHeight),
                    cornerRadius = CornerRadius(4.dp.toPx()),
                )
            }
        }
        WifiChannels.recommendableChannels(band).forEach { channel ->
            val cx = x(WifiChannels.frequencyFromChannel(channel, band))
            drawLine(tick, Offset(cx, stripTop + stripHeight * 0.75f), Offset(cx, size.height), strokeWidth = 1.dp.toPx())
        }
        if (recommendedFrequency != null) {
            val cx = x(recommendedFrequency)
            val half = 6.dp.toPx()
            drawPath(
                path = Path().apply {
                    moveTo(cx - half, 0f)
                    lineTo(cx + half, 0f)
                    lineTo(cx, markerSpace)
                    close()
                },
                color = marker,
            )
            drawLine(marker.copy(alpha = 0.6f), Offset(cx, stripTop), Offset(cx, size.height), strokeWidth = 2.dp.toPx())
        }
        // Subtle highlight on top of the strip for depth.
        drawRoundRect(
            color = Color.White.copy(alpha = 0.06f),
            topLeft = Offset(0f, stripTop),
            size = Size(size.width, stripHeight / 2),
            cornerRadius = radius,
        )
    }
}
