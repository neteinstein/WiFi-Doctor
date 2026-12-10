package org.neteinstein.wifidoctor.feature.signal

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Cable
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChildFriendly
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Microwave
import androidx.compose.material.icons.rounded.PhoneInTalk
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.math.abs
import kotlin.math.roundToInt
import org.koin.compose.viewmodel.koinViewModel
import org.neteinstein.wifidoctor.core.designsystem.component.EmptyState
import org.neteinstein.wifidoctor.core.designsystem.component.EnterAnimation
import org.neteinstein.wifidoctor.core.designsystem.component.Pill
import org.neteinstein.wifidoctor.core.designsystem.component.SectionHeader
import org.neteinstein.wifidoctor.core.designsystem.component.WifiDoctorCard
import org.neteinstein.wifidoctor.core.designsystem.theme.WifiDoctorTheme
import org.neteinstein.wifidoctor.core.model.ApplianceComparison
import org.neteinstein.wifidoctor.core.model.ApplianceImpact
import org.neteinstein.wifidoctor.core.model.InterferenceClue
import org.neteinstein.wifidoctor.core.model.InterferenceReport
import org.neteinstein.wifidoctor.core.model.InterferenceSource
import org.neteinstein.wifidoctor.core.model.InterferenceVerdict
import org.neteinstein.wifidoctor.core.model.WifiBand
import org.neteinstein.wifidoctor.core.ui.labelRes
import org.neteinstein.wifidoctor.feature.signal.component.SignalChart

@Composable
fun InterferenceRoute(onBack: () -> Unit, modifier: Modifier = Modifier, viewModel: InterferenceViewModel = koinViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    InterferenceScreen(
        state = state,
        onBack = onBack,
        modifier = modifier,
        onStart = viewModel::start,
        onTestAppliance = viewModel::testAppliance,
    )
}

@Composable
internal fun InterferenceScreen(
    state: InterferenceUiState,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onStart: () -> Unit = {},
    onTestAppliance: () -> Unit = {},
) {
    SignalScaffold(title = stringResource(R.string.interference_title), onBack = onBack, modifier = modifier) {
        AnimatedContent(targetState = state.stage, label = "interferenceStage") { stage ->
            when (stage) {
                InterferenceStage.NOT_CONNECTED -> EmptyState(
                    icon = Icons.Rounded.WifiOff,
                    title = stringResource(R.string.signal_not_connected_title),
                    message = stringResource(R.string.interference_not_connected_message),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Button(onClick = onStart) { Text(stringResource(R.string.interference_try_again)) }
                }

                else -> ScrollingColumn {
                    EnterAnimation(index = 0) { IntroCard(state, onStart) }
                    state.report?.let { report ->
                        EnterAnimation(index = 1) { VerdictCard(report) }
                        report.clues.forEach { clue -> EnterAnimation(index = 2) { ClueCard(clue) } }
                        EnterAnimation(index = 3) { ApplianceCard(state, onTestAppliance) }
                        if (report.suspects.isNotEmpty()) EnterAnimation(index = 4) { SuspectsCard(report) }
                    }
                }
            }
        }
    }
}

@Composable
private fun IntroCard(state: InterferenceUiState, onStart: () -> Unit) {
    val checking = state.stage == InterferenceStage.CHECKING
    WifiDoctorCard(contentPadding = 16.dp) {
        SectionHeader(title = stringResource(R.string.interference_intro_title))
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.interference_intro_body), style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(16.dp))
        AnimatedContent(targetState = checking, label = "checking") { running ->
            if (running) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.interference_checking), style = MaterialTheme.typography.titleSmall)
                    LinearProgressIndicator(progress = { state.progress }, modifier = Modifier.fillMaxWidth())
                    SignalChart(state.samples, noiseFloorDbm = NOISE_FLOOR_20_MHZ, modifier = Modifier.fillMaxWidth().height(120.dp))
                }
            } else {
                Button(onClick = onStart, enabled = !state.isTestingAppliance) {
                    Icon(Icons.Rounded.Radar, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(if (state.report == null) R.string.interference_start else R.string.interference_again))
                }
            }
        }
    }
}

/** For the live chart while checking: the axis only needs to be roughly right. */
private const val NOISE_FLOOR_20_MHZ = -94

@Composable
private fun VerdictCard(report: InterferenceReport) {
    val colors = WifiDoctorTheme.extendedColors
    val (icon, color, title, body) = when (report.verdict) {
        InterferenceVerdict.NONE_DETECTED -> Verdict(
            Icons.Rounded.CheckCircle,
            colors.congestionLow,
            R.string.interference_verdict_none_title,
            R.string.interference_verdict_none_body,
        )

        InterferenceVerdict.POSSIBLE -> Verdict(
            Icons.Rounded.Warning,
            colors.congestionModerate,
            R.string.interference_verdict_possible_title,
            R.string.interference_verdict_possible_body,
        )

        InterferenceVerdict.LIKELY -> Verdict(
            Icons.Rounded.Error,
            colors.congestionSevere,
            R.string.interference_verdict_likely_title,
            R.string.interference_verdict_likely_body,
        )
    }
    WifiDoctorCard(containerColor = color.copy(alpha = 0.12f), contentPadding = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(icon, color)
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(body), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        report.band?.let { band ->
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill(text = stringResource(band.labelRes), color = MaterialTheme.colorScheme.primary)
                report.sample.channelUtilization?.let {
                    Pill(
                        text = stringResource(R.string.interference_busy, (it * PERCENT).roundToInt()),
                        color = MaterialTheme.colorScheme.tertiary,
                    )
                }
                report.sample.medianLinkSpeedMbps?.let {
                    Pill(text = stringResource(R.string.signal_mbps, it), color = MaterialTheme.colorScheme.secondary)
                }
            }
            if (band == WifiBand.GHZ_2_4 && report.verdict != InterferenceVerdict.NONE_DETECTED) {
                Spacer(Modifier.height(12.dp))
                Tip(Icons.Rounded.Lightbulb, stringResource(R.string.interference_tip_5ghz))
            }
        }
    }
}

private data class Verdict(val icon: ImageVector, val color: Color, val title: Int, val body: Int)

private const val PERCENT = 100

/** Smaller changes in wobble are noise in the measurement itself. */
private const val MIN_WOBBLE_CHANGE_DB = 0.5f

@Composable
private fun IconBadge(icon: ImageVector, color: Color) {
    Surface(shape = CircleShape, color = color.copy(alpha = 0.18f), modifier = Modifier.size(40.dp)) {
        Box(contentAlignment = Alignment.Center) { Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(22.dp)) }
    }
}

@Composable
private fun ClueCard(clue: InterferenceClue) {
    val (icon, title, body) = when (clue) {
        is InterferenceClue.BusyChannel -> Triple(
            Icons.Rounded.Speed,
            stringResource(R.string.interference_clue_busy_title, (clue.utilization * PERCENT).roundToInt()),
            pluralStringResource(R.plurals.interference_clue_busy_body, clue.visibleNetworks, clue.visibleNetworks),
        )

        is InterferenceClue.SlowLink -> Triple(
            Icons.AutoMirrored.Rounded.TrendingDown,
            stringResource(R.string.interference_clue_slow_title),
            stringResource(R.string.interference_clue_slow_body, clue.linkSpeedMbps, clue.expectedMbps),
        )

        is InterferenceClue.UnstableSignal -> Triple(
            Icons.Rounded.GraphicEq,
            stringResource(R.string.interference_clue_unstable_title),
            stringResource(R.string.interference_clue_unstable_body, clue.stabilityDb),
        )

        is InterferenceClue.SignalDrops -> Triple(
            Icons.Rounded.Warning,
            stringResource(R.string.interference_clue_drops_title),
            pluralStringResource(R.plurals.interference_clue_drops_body, clue.count, clue.count),
        )
    }
    WifiDoctorCard(contentPadding = 16.dp) {
        Row {
            IconBadge(icon, WifiDoctorTheme.extendedColors.congestionHigh)
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun ApplianceCard(state: InterferenceUiState, onTestAppliance: () -> Unit) {
    WifiDoctorCard(contentPadding = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(Icons.Rounded.Science, MaterialTheme.colorScheme.primary)
            Text(
                stringResource(R.string.interference_appliance_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(start = 12.dp),
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.interference_appliance_body), style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(12.dp))
        AnimatedVisibility(visible = state.isTestingAppliance) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.interference_appliance_running), style = MaterialTheme.typography.titleSmall)
                LinearProgressIndicator(progress = { state.progress }, modifier = Modifier.fillMaxWidth())
            }
        }
        state.comparison?.let { ComparisonResult(it) }
        AnimatedVisibility(visible = !state.isTestingAppliance) {
            FilledTonalButton(onClick = onTestAppliance, modifier = Modifier.padding(top = 8.dp)) {
                Text(
                    stringResource(
                        if (state.comparison ==
                            null
                        ) {
                            R.string.interference_appliance_start
                        } else {
                            R.string.interference_appliance_again
                        },
                    ),
                )
            }
        }
    }
}

@Composable
private fun ComparisonResult(comparison: ApplianceComparison) {
    val colors = WifiDoctorTheme.extendedColors
    val (color, title) = when (comparison.impact) {
        ApplianceImpact.NONE -> colors.congestionLow to R.string.interference_appliance_none
        ApplianceImpact.SOME -> colors.congestionModerate to R.string.interference_appliance_some
        ApplianceImpact.STRONG -> colors.congestionSevere to R.string.interference_appliance_strong
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(stringResource(title), style = MaterialTheme.typography.titleSmall, color = color)
        comparison.linkSpeedChangePercent?.let {
            Text(stringResource(R.string.interference_appliance_speed, it), style = MaterialTheme.typography.bodyMedium)
        }
        comparison.utilizationChangePoints?.let {
            Text(pluralStringResource(R.plurals.interference_appliance_busy, it, it), style = MaterialTheme.typography.bodyMedium)
        }
        comparison.stabilityChangeDb?.takeIf { abs(it) >= MIN_WOBBLE_CHANGE_DB }?.let {
            Text(stringResource(R.string.interference_appliance_wobble, it), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun SuspectsCard(report: InterferenceReport) {
    WifiDoctorCard(contentPadding = 16.dp) {
        SectionHeader(
            title = stringResource(R.string.interference_suspects_title),
            subtitle = report.band?.let { stringResource(R.string.interference_suspects_subtitle, stringResource(it.labelRes)) },
        )
        Spacer(Modifier.height(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            report.suspects.forEach { source ->
                Row {
                    Icon(source.icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text(stringResource(source.titleRes), style = MaterialTheme.typography.titleSmall)
                        Text(
                            stringResource(source.adviceRes),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

private val InterferenceSource.icon: ImageVector
    get() = when (this) {
        InterferenceSource.MICROWAVE_OVEN -> Icons.Rounded.Microwave
        InterferenceSource.BLUETOOTH -> Icons.Rounded.Bluetooth
        InterferenceSource.BABY_MONITOR -> Icons.Rounded.ChildFriendly
        InterferenceSource.SMART_HOME -> Icons.Rounded.Lightbulb
        InterferenceSource.CORDLESS_PHONE, InterferenceSource.CORDLESS_PHONE_5_8 -> Icons.Rounded.PhoneInTalk
        InterferenceSource.USB3_AND_CABLES -> Icons.Rounded.Cable
        InterferenceSource.VIDEO_SENDER -> Icons.Rounded.Videocam
        InterferenceSource.RADAR -> Icons.Rounded.Radar
    }

private val InterferenceSource.titleRes: Int
    get() = when (this) {
        InterferenceSource.MICROWAVE_OVEN -> R.string.interference_source_microwave
        InterferenceSource.BLUETOOTH -> R.string.interference_source_bluetooth
        InterferenceSource.BABY_MONITOR -> R.string.interference_source_baby_monitor
        InterferenceSource.SMART_HOME -> R.string.interference_source_smart_home
        InterferenceSource.CORDLESS_PHONE -> R.string.interference_source_cordless
        InterferenceSource.USB3_AND_CABLES -> R.string.interference_source_usb3
        InterferenceSource.VIDEO_SENDER -> R.string.interference_source_video_sender
        InterferenceSource.CORDLESS_PHONE_5_8 -> R.string.interference_source_cordless_5_8
        InterferenceSource.RADAR -> R.string.interference_source_radar
    }

private val InterferenceSource.adviceRes: Int
    get() = when (this) {
        InterferenceSource.MICROWAVE_OVEN -> R.string.interference_source_microwave_advice
        InterferenceSource.BLUETOOTH -> R.string.interference_source_bluetooth_advice
        InterferenceSource.BABY_MONITOR -> R.string.interference_source_baby_monitor_advice
        InterferenceSource.SMART_HOME -> R.string.interference_source_smart_home_advice
        InterferenceSource.CORDLESS_PHONE -> R.string.interference_source_cordless_advice
        InterferenceSource.USB3_AND_CABLES -> R.string.interference_source_usb3_advice
        InterferenceSource.VIDEO_SENDER -> R.string.interference_source_video_sender_advice
        InterferenceSource.CORDLESS_PHONE_5_8 -> R.string.interference_source_cordless_5_8_advice
        InterferenceSource.RADAR -> R.string.interference_source_radar_advice
    }
