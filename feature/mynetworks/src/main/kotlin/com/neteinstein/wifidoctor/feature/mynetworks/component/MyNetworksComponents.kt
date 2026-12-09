package com.neteinstein.wifidoctor.feature.mynetworks.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.neteinstein.wifidoctor.core.designsystem.component.AnimatedCounter
import com.neteinstein.wifidoctor.core.designsystem.component.ArcGauge
import com.neteinstein.wifidoctor.core.designsystem.component.Pill
import com.neteinstein.wifidoctor.core.designsystem.component.SignalBars
import com.neteinstein.wifidoctor.core.designsystem.component.WifiDoctorCard
import com.neteinstein.wifidoctor.core.designsystem.theme.WifiDoctorTheme
import com.neteinstein.wifidoctor.core.model.NetworkGroup
import com.neteinstein.wifidoctor.core.model.NetworkKey
import com.neteinstein.wifidoctor.core.model.OptimizationReport
import com.neteinstein.wifidoctor.core.model.SignalStrength
import com.neteinstein.wifidoctor.core.model.TipImpact
import com.neteinstein.wifidoctor.core.ui.R as CoreUiR
import com.neteinstein.wifidoctor.core.ui.color
import com.neteinstein.wifidoctor.core.ui.component.OwnedPill
import com.neteinstein.wifidoctor.core.ui.labelRes
import com.neteinstein.wifidoctor.feature.mynetworks.NetworkCandidate
import com.neteinstein.wifidoctor.feature.mynetworks.R

private const val TUNED_SCORE = 90
private const val FAIR_SCORE = 70

/** How well tuned the user's networks are, as a score gauge with a one-line verdict. */
@Composable
internal fun HealthHeroCard(report: OptimizationReport, modifier: Modifier = Modifier) {
    val colors = WifiDoctorTheme.extendedColors
    val score = report.score
    val scoreColor = when {
        score >= TUNED_SCORE -> colors.congestionLow
        score >= FAIR_SCORE -> colors.congestionModerate
        else -> colors.congestionHigh
    }
    val tips = report.tips
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(Brush.linearGradient(colors.heroGradient), MaterialTheme.shapes.extraLarge)
            .padding(20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ArcGauge(
                progress = score / OptimizationReport.MAX_SCORE.toFloat(),
                colors = listOf(scoreColor.copy(alpha = 0.7f), scoreColor),
                size = 116.dp,
                strokeWidth = 11.dp,
                trackColor = Color.White.copy(alpha = 0.18f),
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    AnimatedCounter(value = score, style = MaterialTheme.typography.headlineMedium, color = Color.White)
                    Text(stringResource(R.string.mynetworks_score_unit), style = MaterialTheme.typography.labelSmall, color = Color.White)
                }
            }
            Spacer(Modifier.width(18.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(
                        when {
                            score >= TUNED_SCORE -> R.string.mynetworks_verdict_tuned
                            score >= FAIR_SCORE -> R.string.mynetworks_verdict_fair
                            else -> R.string.mynetworks_verdict_poor
                        },
                    ),
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White,
                )
                Text(
                    text = if (tips.isEmpty()) {
                        stringResource(R.string.mynetworks_no_tips)
                    } else {
                        pluralStringResource(R.plurals.mynetworks_tip_count, tips.size, tips.size)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.85f),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    TipImpact.entries.forEach { impact ->
                        val count = tips.count { it.impact == impact }
                        if (count > 0) ImpactCount(impact, count)
                    }
                }
            }
        }
    }
}

@Composable
private fun ImpactCount(impact: TipImpact, count: Int) {
    Surface(shape = MaterialTheme.shapes.small, color = Color.White.copy(alpha = 0.16f), contentColor = Color.White) {
        Row(Modifier.padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).background(impact.color(), CircleShape))
            Spacer(Modifier.width(6.dp))
            Text(
                text = stringResource(R.string.mynetworks_impact_count, count, stringResource(impact.labelRes)),
                style = MaterialTheme.typography.labelMedium,
            )
        }
    }
}

/** First-run explanation, with a one-tap claim for the network the device is connected to. */
@Composable
internal fun IntroCard(connected: NetworkCandidate?, onClaim: (NetworkKey) -> Unit, modifier: Modifier = Modifier) {
    WifiDoctorCard(modifier = modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(56.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Router, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                }
            }
            Spacer(Modifier.width(16.dp))
            Text(stringResource(R.string.mynetworks_intro_title), style = MaterialTheme.typography.titleLarge)
        }
        Spacer(Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.mynetworks_intro_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (connected != null) {
            Spacer(Modifier.height(16.dp))
            FilledTonalButton(onClick = { onClaim(connected.group.key) }) {
                Icon(Icons.Rounded.Home, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.mynetworks_claim_connected, connected.group.displayName()))
            }
        }
    }
}

/**
 * A network as one checkable row: checked means the user controls it. Owned rows also list every access
 * point (band, channel, width, signal) so the user sees what the tips refer to.
 */
@Composable
internal fun NetworkOwnershipRow(
    group: NetworkGroup,
    isOwned: Boolean,
    isConnected: Boolean,
    tipCount: Int,
    onOwnedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val container by animateColorAsState(
        if (isOwned) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f) else MaterialTheme.colorScheme.surfaceContainerLow,
        label = "ownershipContainer",
    )
    val strength = group.strongestRssiDbm?.let(SignalStrength::fromRssi)
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .toggleable(value = isOwned, role = Role.Checkbox, onValueChange = onOwnedChange),
        shape = MaterialTheme.shapes.large,
        color = container,
        border = if (isOwned) BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)) else null,
    ) {
        Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SignalBars(
                    bars = strength?.bars ?: 0,
                    color = strength?.color() ?: MaterialTheme.colorScheme.onSurfaceVariant,
                    size = 22.dp,
                )
                Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = group.displayName(),
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (isOwned) OwnedPill()
                    }
                    Text(
                        text = summary(group, isConnected, tipCount),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                // The whole row toggles; the checkbox only mirrors the state.
                Checkbox(checked = isOwned, onCheckedChange = null)
                Spacer(Modifier.width(8.dp))
            }
            if (isOwned && group.radios.isNotEmpty()) {
                FlowRow(
                    modifier = Modifier.padding(top = 10.dp, start = 36.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    group.radios.forEach { radio ->
                        Pill(
                            text = stringResource(
                                R.string.mynetworks_radio,
                                stringResource(radio.band.labelRes),
                                radio.channel,
                                radio.channelWidth.totalWidthMhz,
                            ),
                            color = radio.band.color(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun summary(group: NetworkGroup, isConnected: Boolean, tipCount: Int): String {
    val parts = buildList {
        if (isConnected) add(stringResource(R.string.mynetworks_connected))
        if (group.isInRange) {
            add(group.bands.map { stringResource(it.labelRes) }.joinToString(" · "))
            if (group.radios.size > 1) add(pluralStringResource(R.plurals.mynetworks_access_points, group.radios.size, group.radios.size))
        } else {
            add(stringResource(R.string.mynetworks_out_of_range))
        }
        if (tipCount > 0) add(pluralStringResource(R.plurals.mynetworks_tip_count, tipCount, tipCount))
    }
    return parts.joinToString(" · ")
}

@Composable
private fun NetworkGroup.displayName(): String = if (isHidden) stringResource(CoreUiR.string.core_ui_hidden_network) else name
