package org.neteinstein.wifidoctor.core.ui.component

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Mail
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.SignalWifiBad
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.neteinstein.wifidoctor.core.designsystem.component.Pill
import org.neteinstein.wifidoctor.core.designsystem.component.WifiDoctorCard
import org.neteinstein.wifidoctor.core.designsystem.theme.WifiDoctorTheme
import org.neteinstein.wifidoctor.core.model.Readiness
import org.neteinstein.wifidoctor.core.model.SignalAssessment
import org.neteinstein.wifidoctor.core.model.SignalInsight
import org.neteinstein.wifidoctor.core.model.WifiActivity
import org.neteinstein.wifidoctor.core.ui.R
import org.neteinstein.wifidoctor.core.ui.displayName
import org.neteinstein.wifidoctor.core.ui.labelRes

@get:StringRes
val WifiActivity.labelRes: Int
    get() = when (this) {
        WifiActivity.CALLS_AND_VIDEO -> R.string.core_ui_activity_calls
        WifiActivity.BROWSING -> R.string.core_ui_activity_browsing
        WifiActivity.BASIC -> R.string.core_ui_activity_basic
    }

val WifiActivity.icon: ImageVector
    get() = when (this) {
        WifiActivity.CALLS_AND_VIDEO -> Icons.Rounded.Videocam
        WifiActivity.BROWSING -> Icons.Rounded.Language
        WifiActivity.BASIC -> Icons.Rounded.Mail
    }

@get:StringRes
val Readiness.labelRes: Int
    get() = when (this) {
        Readiness.READY -> R.string.core_ui_readiness_ready
        Readiness.MARGINAL -> R.string.core_ui_readiness_marginal
        Readiness.NOT_READY -> R.string.core_ui_readiness_not_ready
    }

@Composable
@ReadOnlyComposable
fun Readiness.color(): Color {
    val colors = WifiDoctorTheme.extendedColors
    return when (this) {
        Readiness.READY -> colors.congestionLow
        Readiness.MARGINAL -> colors.congestionModerate
        Readiness.NOT_READY -> colors.congestionSevere
    }
}

/**
 * What the signal is good enough for: calls and video (-67 dBm), browsing (-70 dBm) and messages
 * (-80 dBm), each with its threshold so the user learns the numbers.
 */
@Composable
fun ActivityReadinessRow(assessment: SignalAssessment, modifier: Modifier = Modifier) {
    Row(modifier = modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        assessment.readiness.forEach { item ->
            val color = item.readiness.color()
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Surface(shape = CircleShape, color = color.copy(alpha = 0.16f), modifier = Modifier.size(40.dp)) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(item.activity.icon, contentDescription = null, tint = color, modifier = Modifier.size(22.dp))
                    }
                }
                Text(
                    text = stringResource(item.activity.labelRes),
                    style = MaterialTheme.typography.labelLarge,
                    textAlign = TextAlign.Center,
                )
                Pill(text = stringResource(item.readiness.labelRes), color = color)
                Text(
                    text = stringResource(R.string.core_ui_activity_threshold, item.activity.minimumRssiDbm, item.activity.minimumSnrDb),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/** One insight about the signal where the user stands: what is wrong, and what to do about it. */
@Composable
fun SignalInsightCard(insight: SignalInsight, modifier: Modifier = Modifier) {
    val colors = WifiDoctorTheme.extendedColors
    val (icon, color) = when (insight) {
        SignalInsight.Excellent -> Icons.Rounded.CheckCircle to colors.congestionLow
        is SignalInsight.TooWeakForBrowsing -> Icons.Rounded.SignalWifiBad to colors.congestionSevere
        is SignalInsight.TooWeakForCalls -> Icons.Rounded.SignalWifiBad to colors.congestionHigh
        is SignalInsight.LowSnr -> Icons.Rounded.GraphicEq to colors.congestionModerate
        is SignalInsight.LoudNeighbour -> Icons.Rounded.Campaign to colors.congestionModerate
        is SignalInsight.SwitchBand -> Icons.Rounded.SwapHoriz to colors.band5
        is SignalInsight.SlowLink -> Icons.AutoMirrored.Rounded.TrendingDown to colors.congestionHigh
    }
    val (title, body) = insightText(insight)
    WifiDoctorCard(modifier = modifier.fillMaxWidth(), contentPadding = 16.dp) {
        Row(verticalAlignment = Alignment.Top) {
            Surface(shape = CircleShape, color = color.copy(alpha = 0.16f), modifier = Modifier.size(40.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(22.dp))
                }
            }
            Column(modifier = Modifier.weight(1f).padding(start = 12.dp)) {
                Text(text = title, style = MaterialTheme.typography.titleSmall)
                Text(text = body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun insightText(insight: SignalInsight): Pair<String, String> = when (insight) {
    SignalInsight.Excellent -> stringResource(R.string.core_ui_insight_excellent_title) to
        stringResource(R.string.core_ui_insight_excellent_body)

    is SignalInsight.TooWeakForCalls -> stringResource(R.string.core_ui_insight_weak_calls_title) to
        stringResource(R.string.core_ui_insight_weak_calls_body, insight.shortfallDb)

    is SignalInsight.TooWeakForBrowsing -> stringResource(R.string.core_ui_insight_weak_browsing_title) to
        stringResource(R.string.core_ui_insight_weak_browsing_body, insight.shortfallDb)

    is SignalInsight.LowSnr -> stringResource(R.string.core_ui_insight_low_snr_title) to
        stringResource(R.string.core_ui_insight_low_snr_body, insight.snrDb)

    is SignalInsight.LoudNeighbour -> stringResource(R.string.core_ui_insight_neighbour_title) to
        stringResource(R.string.core_ui_insight_neighbour_body, insight.neighbour.displayName(), insight.marginDb)

    is SignalInsight.SwitchBand -> {
        val band = stringResource(insight.band.labelRes)
        stringResource(R.string.core_ui_insight_band_title, band) to
            stringResource(R.string.core_ui_insight_band_body, band, insight.rssiDbm)
    }

    is SignalInsight.SlowLink -> stringResource(R.string.core_ui_insight_slow_link_title) to
        stringResource(R.string.core_ui_insight_slow_link_body, insight.linkSpeedMbps, insight.expectedMbps)
}

/** The estimated SNR and noise floor, said to be estimates. */
@Composable
fun SnrSummary(assessment: SignalAssessment, modifier: Modifier = Modifier) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(
            Icons.Rounded.NetworkCheck,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = stringResource(R.string.core_ui_snr_summary, assessment.snrDb, assessment.noiseFloorDbm),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
