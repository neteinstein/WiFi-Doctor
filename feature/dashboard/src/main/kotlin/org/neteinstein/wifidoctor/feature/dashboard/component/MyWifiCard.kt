package org.neteinstein.wifidoctor.feature.dashboard.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.neteinstein.wifidoctor.core.designsystem.component.AnimatedCounter
import org.neteinstein.wifidoctor.core.designsystem.component.ArcGauge
import org.neteinstein.wifidoctor.core.designsystem.component.WifiDoctorCard
import org.neteinstein.wifidoctor.core.designsystem.theme.WifiDoctorTheme
import org.neteinstein.wifidoctor.core.model.NetworkKey
import org.neteinstein.wifidoctor.core.model.OptimizationReport
import org.neteinstein.wifidoctor.core.model.ScanStability
import org.neteinstein.wifidoctor.core.ui.color
import org.neteinstein.wifidoctor.core.ui.component.measuringLabel
import org.neteinstein.wifidoctor.core.ui.component.tipText
import org.neteinstein.wifidoctor.feature.dashboard.R

private const val GOOD_SCORE = 90
private const val FAIR_SCORE = 70

/**
 * The user's own networks at a glance: their score and the most important tip (flagged while too few scans
 * back it), or, before they have picked any, an invitation to do so (with a one-tap claim of the connected
 * network).
 */
@Composable
internal fun MyWifiCard(
    report: OptimizationReport,
    stability: ScanStability,
    claimableKey: NetworkKey?,
    onClaim: (NetworkKey) -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    WifiDoctorCard(modifier = modifier, onClick = onOpen, contentPadding = 16.dp) {
        if (report.hasOwnedNetworks) {
            OwnedSummary(report, stability, onOpen)
        } else {
            Invitation(claimableKey, onClaim, onOpen)
        }
    }
}

@Composable
private fun OwnedSummary(report: OptimizationReport, stability: ScanStability, onOpen: () -> Unit) {
    val colors = WifiDoctorTheme.extendedColors
    val scoreColor = when {
        report.score >= GOOD_SCORE -> colors.congestionLow
        report.score >= FAIR_SCORE -> colors.congestionModerate
        else -> colors.congestionHigh
    }
    val topTip = report.tips.firstOrNull()
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ArcGauge(
                progress = report.score / OptimizationReport.MAX_SCORE.toFloat(),
                colors = listOf(scoreColor.copy(alpha = 0.6f), scoreColor),
                size = 64.dp,
                strokeWidth = 7.dp,
            ) {
                AnimatedCounter(value = report.score, style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(R.string.dashboard_my_wifi_title), style = MaterialTheme.typography.titleMedium)
                Text(
                    text = if (topTip == null) {
                        stringResource(R.string.dashboard_my_wifi_tuned)
                    } else {
                        pluralStringResource(R.plurals.dashboard_my_wifi_tips, report.tips.size, report.tips.size)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (!stability.isSettled) {
                    Text(
                        text = stability.measuringLabel(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.tertiary,
                    )
                }
            }
        }
        if (topTip != null) {
            Spacer(Modifier.size(12.dp))
            Surface(shape = MaterialTheme.shapes.medium, color = topTip.impact.color().copy(alpha = 0.12f)) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).background(topTip.impact.color(), CircleShape))
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = tipText(topTip).title,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = stringResource(R.string.dashboard_my_wifi_open),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        } else {
            Spacer(Modifier.size(8.dp))
            OutlinedButton(onClick = onOpen) { Text(stringResource(R.string.dashboard_my_wifi_open)) }
        }
    }
}

@Composable
private fun Invitation(claimableKey: NetworkKey?, onClaim: (NetworkKey) -> Unit, onOpen: () -> Unit) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(44.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Router, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.dashboard_my_wifi_invite_title), style = MaterialTheme.typography.titleMedium)
                Text(
                    text = stringResource(R.string.dashboard_my_wifi_invite_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.size(12.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (claimableKey is NetworkKey.Ssid) {
                FilledTonalButton(onClick = { onClaim(claimableKey) }) {
                    Icon(Icons.Rounded.Home, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.dashboard_my_wifi_claim, claimableKey.ssid))
                }
            }
            OutlinedButton(onClick = onOpen) { Text(stringResource(R.string.dashboard_my_wifi_choose)) }
        }
    }
}
