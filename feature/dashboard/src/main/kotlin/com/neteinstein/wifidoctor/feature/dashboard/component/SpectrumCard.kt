package com.neteinstein.wifidoctor.feature.dashboard.component

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.neteinstein.wifidoctor.core.designsystem.component.EmptyState
import com.neteinstein.wifidoctor.core.designsystem.component.SectionHeader
import com.neteinstein.wifidoctor.core.designsystem.component.WifiDoctorCard
import com.neteinstein.wifidoctor.core.designsystem.theme.WifiDoctorMotion
import com.neteinstein.wifidoctor.core.model.BandOccupancy
import com.neteinstein.wifidoctor.core.model.WifiNetwork
import com.neteinstein.wifidoctor.core.ui.component.SpectrumChart
import com.neteinstein.wifidoctor.core.ui.displayName
import com.neteinstein.wifidoctor.core.ui.labelRes
import com.neteinstein.wifidoctor.core.ui.networkColor
import com.neteinstein.wifidoctor.feature.dashboard.R

private const val LEGEND_MAX_ITEMS = 8

@Composable
internal fun SpectrumCard(occupancy: BandOccupancy, isBandSupported: Boolean, modifier: Modifier = Modifier) {
    val bandLabel = stringResource(occupancy.band.labelRes)
    WifiDoctorCard(modifier = modifier, contentPadding = 16.dp) {
        SectionHeader(
            title = stringResource(R.string.dashboard_spectrum_title, bandLabel),
            subtitle = stringResource(R.string.dashboard_spectrum_subtitle),
        )
        Spacer(Modifier.height(12.dp))
        AnimatedContent(
            targetState = occupancy,
            contentKey = { it.band to it.networks.isEmpty() },
            transitionSpec = { fadeIn(tween(WifiDoctorMotion.MEDIUM_MILLIS)).togetherWith(fadeOut(tween(WifiDoctorMotion.SHORT_MILLIS))) },
            label = "spectrum",
        ) { target ->
            if (target.networks.isEmpty()) {
                EmptyState(
                    icon = if (isBandSupported) Icons.Rounded.Celebration else Icons.Rounded.WifiOff,
                    title = stringResource(R.string.dashboard_spectrum_empty_title, stringResource(target.band.labelRes)),
                    message = stringResource(
                        if (isBandSupported) R.string.dashboard_spectrum_empty_message else R.string.dashboard_spectrum_unsupported_message,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                androidx.compose.foundation.layout.Column {
                    SpectrumChart(band = target.band, networks = target.networks, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(12.dp))
                    SpectrumLegend(target.networks)
                }
            }
        }
    }
}

@Composable
private fun SpectrumLegend(networks: List<WifiNetwork>) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        networks.take(LEGEND_MAX_ITEMS).forEach { network ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.size(10.dp).background(networkColor(network.bssid), CircleShape))
                Text(
                    text = network.displayName(),
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 140.dp),
                )
            }
        }
    }
}
