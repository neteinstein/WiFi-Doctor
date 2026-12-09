package com.neteinstein.wifidoctor.feature.dashboard.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.neteinstein.wifidoctor.core.designsystem.component.AnimatedCounter
import com.neteinstein.wifidoctor.core.designsystem.component.ArcGauge
import com.neteinstein.wifidoctor.core.designsystem.theme.WifiDoctorMotion
import com.neteinstein.wifidoctor.core.model.WifiBand
import com.neteinstein.wifidoctor.core.ui.color
import com.neteinstein.wifidoctor.core.ui.labelRes
import com.neteinstein.wifidoctor.feature.dashboard.BandSummary
import com.neteinstein.wifidoctor.feature.dashboard.R

/** Three side-by-side band cards with an occupancy gauge each; the selected one drives the charts below. */
@Composable
internal fun BandSelector(
    bands: List<BandSummary>,
    selectedBand: WifiBand,
    onSelectBand: (WifiBand) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        bands.forEach { summary ->
            BandCard(
                summary = summary,
                selected = summary.band == selectedBand,
                onClick = { onSelectBand(summary.band) },
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
        }
    }
}

@Composable
private fun BandCard(summary: BandSummary, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val bandColor = summary.band.color()
    val scale by animateFloatAsState(if (selected) 1f else 0.95f, WifiDoctorMotion.bouncy(), label = "bandScale")
    val borderWidth by animateDpAsState(if (selected) 2.dp else 1.dp, label = "bandBorder")
    val container by animateColorAsState(
        if (selected) bandColor.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainerLow,
        label = "bandContainer",
    )
    val occupancy = summary.occupancy
    val congestionColor = occupancy.congestion.color()

    Surface(
        onClick = onClick,
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .alpha(if (summary.isSupported) 1f else 0.55f)
            .semantics {
                this.selected = selected
                role = Role.Tab
            },
        shape = MaterialTheme.shapes.large,
        color = container,
        border = BorderStroke(borderWidth, if (selected) bandColor else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
    ) {
        Column(
            modifier = Modifier.padding(vertical = 14.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(text = stringResource(summary.band.labelRes), style = MaterialTheme.typography.titleSmall, color = bandColor)
            ArcGauge(
                progress = occupancy.occupiedFraction,
                colors = listOf(bandColor.copy(alpha = 0.6f), bandColor, congestionColor),
                size = 72.dp,
                strokeWidth = 7.dp,
            ) {
                AnimatedCounter(value = occupancy.networkCount, style = MaterialTheme.typography.titleLarge)
            }
            Text(
                text = when {
                    !summary.isSupported -> stringResource(R.string.dashboard_band_unsupported)

                    else -> stringResource(com.neteinstein.wifidoctor.core.ui.R.string.core_ui_congestion_none).takeIf {
                        occupancy.networkCount ==
                            0
                    }
                        ?: stringResource(occupancy.congestion.labelRes)
                },
                style = MaterialTheme.typography.labelMedium,
                color = if (summary.isSupported) congestionColor else MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            occupancy.recommendedChannel?.let {
                Text(
                    text = stringResource(R.string.dashboard_band_best, it),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
