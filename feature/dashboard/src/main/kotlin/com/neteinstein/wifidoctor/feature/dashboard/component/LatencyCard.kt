package com.neteinstein.wifidoctor.feature.dashboard.component

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.neteinstein.wifidoctor.core.designsystem.component.AnimatedCounter
import com.neteinstein.wifidoctor.core.designsystem.component.Pill
import com.neteinstein.wifidoctor.core.designsystem.component.SectionHeader
import com.neteinstein.wifidoctor.core.designsystem.component.WifiDoctorCard
import com.neteinstein.wifidoctor.core.designsystem.theme.WifiDoctorTheme
import com.neteinstein.wifidoctor.core.domain.usecase.ObserveLatencyUseCase
import com.neteinstein.wifidoctor.core.model.LatencyQuality
import com.neteinstein.wifidoctor.core.model.LatencyReport
import com.neteinstein.wifidoctor.core.model.LatencySnapshot
import com.neteinstein.wifidoctor.core.model.LatencyTarget
import com.neteinstein.wifidoctor.feature.dashboard.R
import kotlin.math.max
import kotlin.math.roundToInt

/** Sparklines never zoom in further than this, so a steady 2 ms link does not look like a storm. */
private const val MIN_CHART_CEILING_MILLIS = 20f
private const val CHART_HEADROOM = 1.15f
private const val LIVE_PULSE_MILLIS = 900

/**
 * Live ping to the router and to the internet, each with its average, a sparkline of the last half
 * minute, jitter and loss; plus shortcuts to full speed and bufferbloat tests, which need far more
 * traffic than a ping.
 */
@Composable
internal fun LatencyCard(
    latency: LatencySnapshot,
    isPaused: Boolean,
    onPausedChange: (Boolean) -> Unit,
    onOpenSpeedTest: () -> Unit,
    onOpenBufferbloatTest: () -> Unit,
    modifier: Modifier = Modifier,
    onAllowLocalNetwork: () -> Unit = {},
) {
    WifiDoctorCard(modifier = modifier) {
        SectionHeader(
            title = stringResource(R.string.dashboard_latency_title),
            subtitle = stringResource(if (isPaused) R.string.dashboard_latency_subtitle_paused else R.string.dashboard_latency_subtitle),
            trailing = {
                AnimatedContent(targetState = isPaused, label = "pingStatus") { paused -> if (paused) PausedBadge() else LiveBadge() }
                Spacer(Modifier.width(4.dp))
                PauseButton(isPaused = isPaused, onPausedChange = onPausedChange)
            },
        )
        Spacer(Modifier.height(16.dp))
        Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            LatencyColumn(
                target = LatencyTarget.ROUTER,
                report = latency.router,
                isPaused = isPaused,
                onAllowLocalNetwork = onAllowLocalNetwork,
                modifier = Modifier.weight(1f),
                isBlocked = latency.isRouterBlocked,
            )
            VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            LatencyColumn(
                target = LatencyTarget.INTERNET,
                report = latency.internet,
                isPaused = isPaused,
                onAllowLocalNetwork = onAllowLocalNetwork,
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(16.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Spacer(Modifier.height(16.dp))
        Text(stringResource(R.string.dashboard_tests_title), style = MaterialTheme.typography.titleSmall)
        Text(
            text = stringResource(R.string.dashboard_tests_body),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(12.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ExternalTestButton(
                icon = Icons.Rounded.Speed,
                label = stringResource(R.string.dashboard_speedtest),
                onClick = onOpenSpeedTest,
                filled = true,
            )
            ExternalTestButton(
                icon = Icons.Rounded.NetworkCheck,
                label = stringResource(R.string.dashboard_bufferbloat_test),
                onClick = onOpenBufferbloatTest,
            )
        }
    }
}

@Composable
private fun ExternalTestButton(icon: ImageVector, label: String, onClick: () -> Unit, filled: Boolean = false) {
    val opensElsewhere = stringResource(R.string.dashboard_opens_externally)
    val content: @Composable () -> Unit = {
        Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(label)
        Spacer(Modifier.width(6.dp))
        Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(14.dp))
    }
    val modifier = Modifier.semantics { contentDescription = "$label, $opensElsewhere" }
    if (filled) {
        FilledTonalButton(onClick = onClick, modifier = modifier) { content() }
    } else {
        OutlinedButton(onClick = onClick, modifier = modifier) { content() }
    }
}

@Composable
private fun LiveBadge() {
    val color = WifiDoctorTheme.extendedColors.congestionLow
    val pulse by rememberInfiniteTransition(label = "live").animateFloat(
        initialValue = 1f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(tween(LIVE_PULSE_MILLIS), RepeatMode.Reverse),
        label = "livePulse",
    )
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).alpha(pulse).background(color, CircleShape))
        Spacer(Modifier.width(6.dp))
        Text(stringResource(R.string.dashboard_latency_live), style = MaterialTheme.typography.labelMedium, color = color)
    }
}

/** Stops or restarts the probes; the choice survives app restarts. */
@Composable
private fun PauseButton(isPaused: Boolean, onPausedChange: (Boolean) -> Unit) {
    FilledTonalIconButton(onClick = { onPausedChange(!isPaused) }, modifier = Modifier.size(40.dp)) {
        AnimatedContent(targetState = isPaused, label = "pauseIcon") { paused ->
            Icon(
                imageVector = if (paused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                contentDescription = stringResource(if (paused) R.string.dashboard_latency_resume else R.string.dashboard_latency_pause),
            )
        }
    }
}

@Composable
private fun PausedBadge() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).background(MaterialTheme.colorScheme.onSurfaceVariant, CircleShape))
        Spacer(Modifier.width(6.dp))
        Text(
            text = stringResource(R.string.dashboard_latency_paused),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun LatencyColumn(
    target: LatencyTarget,
    report: LatencyReport?,
    isPaused: Boolean,
    onAllowLocalNetwork: () -> Unit,
    modifier: Modifier = Modifier,
    isBlocked: Boolean = false,
) {
    val quality = report?.quality
    // Frozen numbers keep their colour so they stay readable; only the "waiting" grey changes meaning.
    val color = quality.color()
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = if (target == LatencyTarget.ROUTER) Icons.Rounded.Router else Icons.Rounded.Public,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = stringResource(
                    if (target ==
                        LatencyTarget.ROUTER
                    ) {
                        R.string.dashboard_latency_router
                    } else {
                        R.string.dashboard_latency_internet
                    },
                ),
                style = MaterialTheme.typography.labelLarge,
            )
        }
        Text(
            text = report?.host ?: stringResource(R.string.dashboard_latency_router_unknown),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (isBlocked) {
            LocalNetworkBlocked(onAllow = onAllowLocalNetwork)
        } else {
            Row(verticalAlignment = Alignment.Bottom) {
                val average = report?.averageMillis
                if (average != null) {
                    AnimatedCounter(
                        value = average.roundToInt(),
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = color,
                    )
                } else {
                    Text("–", style = MaterialTheme.typography.headlineMedium, color = color)
                }
                Spacer(Modifier.width(4.dp))
                Text(
                    text = stringResource(R.string.dashboard_latency_ms),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 6.dp),
                )
            }
            Pill(
                text = stringResource(if (quality == null && isPaused) R.string.dashboard_latency_paused else quality.labelRes),
                color = color,
            )
            Sparkline(
                samples = report?.samples.orEmpty(),
                color = color,
                lostColor = WifiDoctorTheme.extendedColors.congestionSevere,
                gridColor = WifiDoctorTheme.extendedColors.chartGrid,
                modifier = Modifier.fillMaxWidth().height(40.dp),
            )
            Text(
                text = when {
                    quality == LatencyQuality.NO_REPLY && target == LatencyTarget.ROUTER -> stringResource(
                        R.string.dashboard_latency_router_silent,
                    )

                    report == null || report.samples.isEmpty() -> stringResource(R.string.dashboard_latency_pending_details)

                    else -> stringResource(
                        R.string.dashboard_latency_details,
                        report.jitterMillis?.let { stringResource(R.string.dashboard_latency_ms_value, it.roundToInt()) } ?: "–",
                        report.lossPercent,
                    )
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Android 17+ keeps apps away from devices on the local network, the router included, until the user agrees. */
@Composable
private fun LocalNetworkBlocked(onAllow: () -> Unit) {
    Text(
        text = stringResource(R.string.dashboard_latency_router_blocked),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    FilledTonalButton(onClick = onAllow, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)) {
        Icon(Icons.Rounded.Lan, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(stringResource(R.string.dashboard_latency_allow))
    }
}

/** The last [ObserveLatencyUseCase.WINDOW] probes, newest on the right; a red tick marks each lost one. */
@Composable
private fun Sparkline(samples: List<Float?>, color: Color, lostColor: Color, gridColor: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val slots = ObserveLatencyUseCase.WINDOW
        val step = size.width / (slots - 1)
        val ceiling = max(samples.filterNotNull().maxOrNull() ?: 0f, MIN_CHART_CEILING_MILLIS) * CHART_HEADROOM
        val firstSlot = slots - samples.size
        val points = samples.mapIndexed { index, rtt -> rtt?.let { Offset((firstSlot + index) * step, size.height * (1f - it / ceiling)) } }

        drawLine(gridColor, Offset(0f, size.height), Offset(size.width, size.height), strokeWidth = 1.dp.toPx())
        points.runs().forEach { run -> drawRun(run, color) }
        samples.forEachIndexed { index, rtt ->
            if (rtt == null) {
                val x = (firstSlot + index) * step
                drawLine(lostColor, Offset(x, size.height), Offset(x, size.height - 8.dp.toPx()), 2.dp.toPx(), StrokeCap.Round)
            }
        }
        points.lastOrNull()?.let { latest -> drawCircle(color, radius = 3.dp.toPx(), center = latest) }
    }
}

/** Consecutive replies; a lost probe breaks the line. */
private fun List<Offset?>.runs(): List<List<Offset>> = fold(mutableListOf(mutableListOf<Offset>())) { runs, point ->
    if (point == null) runs.add(mutableListOf()) else runs.last().add(point)
    runs
}.filter { it.isNotEmpty() }

private fun DrawScope.drawRun(run: List<Offset>, color: Color) {
    if (run.size == 1) {
        drawCircle(color, radius = 2.dp.toPx(), center = run.first())
        return
    }
    val line = Path().apply {
        moveTo(run.first().x, run.first().y)
        run.drop(1).forEach { lineTo(it.x, it.y) }
    }
    val area = Path().apply {
        addPath(line)
        lineTo(run.last().x, size.height)
        lineTo(run.first().x, size.height)
        close()
    }
    drawPath(area, Brush.verticalGradient(listOf(color.copy(alpha = 0.28f), color.copy(alpha = 0f))))
    drawPath(line, color, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
}

@Composable
private fun LatencyQuality?.color(): Color {
    val colors = WifiDoctorTheme.extendedColors
    return when (this) {
        LatencyQuality.EXCELLENT, LatencyQuality.GOOD -> colors.congestionLow
        LatencyQuality.FAIR -> colors.congestionModerate
        LatencyQuality.POOR -> colors.congestionHigh
        LatencyQuality.NO_REPLY -> colors.congestionSevere
        null -> MaterialTheme.colorScheme.onSurfaceVariant
    }
}

private val LatencyQuality?.labelRes: Int
    get() = when (this) {
        LatencyQuality.EXCELLENT -> R.string.dashboard_latency_excellent
        LatencyQuality.GOOD -> R.string.dashboard_latency_good
        LatencyQuality.FAIR -> R.string.dashboard_latency_fair
        LatencyQuality.POOR -> R.string.dashboard_latency_poor
        LatencyQuality.NO_REPLY -> R.string.dashboard_latency_no_reply
        null -> R.string.dashboard_latency_measuring_short
    }
