package org.neteinstein.wifidoctor.feature.signal

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Microwave
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.koin.compose.viewmodel.koinViewModel
import org.neteinstein.wifidoctor.core.designsystem.component.AnimatedCounter
import org.neteinstein.wifidoctor.core.designsystem.component.ArcGauge
import org.neteinstein.wifidoctor.core.designsystem.component.AuroraBackground
import org.neteinstein.wifidoctor.core.designsystem.component.EmptyState
import org.neteinstein.wifidoctor.core.designsystem.component.EnterAnimation
import org.neteinstein.wifidoctor.core.designsystem.component.Pill
import org.neteinstein.wifidoctor.core.designsystem.component.SectionHeader
import org.neteinstein.wifidoctor.core.designsystem.component.WifiDoctorCard
import org.neteinstein.wifidoctor.core.designsystem.theme.tabularNumbers
import org.neteinstein.wifidoctor.core.model.SignalMeter
import org.neteinstein.wifidoctor.core.model.SignalStrength
import org.neteinstein.wifidoctor.core.ui.R as CoreUiR
import org.neteinstein.wifidoctor.core.ui.color
import org.neteinstein.wifidoctor.core.ui.component.ActivityReadinessRow
import org.neteinstein.wifidoctor.core.ui.component.SignalInsightCard
import org.neteinstein.wifidoctor.core.ui.component.SnrSummary
import org.neteinstein.wifidoctor.core.ui.labelRes
import org.neteinstein.wifidoctor.feature.signal.component.SignalChart

internal val CONTENT_MAX_WIDTH = 720.dp

@Composable
fun SignalMeterRoute(
    onBack: () -> Unit,
    onOpenSiteSurvey: () -> Unit,
    onOpenInterferenceCheck: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SignalMeterViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LifecycleStartEffect(viewModel) {
        viewModel.onStart()
        onStopOrDispose { }
    }
    SignalMeterScreen(
        state = state,
        onBack = onBack,
        modifier = modifier,
        onOpenSiteSurvey = onOpenSiteSurvey,
        onOpenInterferenceCheck = onOpenInterferenceCheck,
    )
}

@Composable
internal fun SignalMeterScreen(
    state: SignalMeterUiState,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenSiteSurvey: () -> Unit = {},
    onOpenInterferenceCheck: () -> Unit = {},
) {
    SignalScaffold(title = stringResource(R.string.signal_meter_title), onBack = onBack, modifier = modifier) {
        AnimatedContent(targetState = state, contentKey = { it::class }, label = "meterState") { target ->
            when (target) {
                SignalMeterUiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }

                SignalMeterUiState.NotConnected -> EmptyState(
                    icon = Icons.Rounded.WifiOff,
                    title = stringResource(R.string.signal_not_connected_title),
                    message = stringResource(R.string.signal_not_connected_message),
                    modifier = Modifier.fillMaxWidth(),
                )

                is SignalMeterUiState.Measuring -> MeterContent(target.meter, onOpenSiteSurvey, onOpenInterferenceCheck)
            }
        }
    }
}

/** Shared frame of the signal screens: transparent bar with Back over the aurora. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun SignalScaffold(title: String, onBack: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    AuroraBackground(modifier = modifier.fillMaxSize()) {
        Scaffold(
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onBackground,
            contentWindowInsets = WindowInsets(0),
            topBar = {
                TopAppBar(
                    title = { Text(title) },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.signal_back))
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                )
            },
        ) { padding ->
            Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.TopCenter) { content() }
        }
    }
}

@Composable
internal fun ScrollingColumn(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .widthIn(max = CONTENT_MAX_WIDTH)
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        content = content,
    )
}

@Composable
private fun MeterContent(meter: SignalMeter, onOpenSiteSurvey: () -> Unit, onOpenInterferenceCheck: () -> Unit) {
    ScrollingColumn {
        EnterAnimation(index = 0) { MeterHero(meter) }
        EnterAnimation(index = 1) {
            WifiDoctorCard(contentPadding = 16.dp) {
                SectionHeader(
                    title = stringResource(R.string.signal_ready_title),
                    subtitle = stringResource(R.string.signal_ready_subtitle),
                )
                Spacer(Modifier.height(12.dp))
                ActivityReadinessRow(meter.assessment)
            }
        }
        EnterAnimation(index = 2) { HistoryCard(meter) }
        EnterAnimation(index = 3) { LinkCard(meter) }
        meter.assessment.insights.forEachIndexed { index, insight ->
            EnterAnimation(index = 4 + index) { SignalInsightCard(insight) }
        }
        EnterAnimation(index = 5) { PlacementCard(onOpenSiteSurvey, onOpenInterferenceCheck) }
    }
}

@Composable
private fun MeterHero(meter: SignalMeter) {
    val assessment = meter.assessment
    val strength = assessment.strength
    val connected = meter.connected
    WifiDoctorCard(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = connected.ssid ?: stringResource(R.string.signal_unknown_network),
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            connected.bssid?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                connected.band?.let { Pill(text = stringResource(it.labelRes), color = it.color()) }
                connected.channel?.let {
                    Pill(text = stringResource(CoreUiR.string.core_ui_channel_long, it), color = MaterialTheme.colorScheme.tertiary)
                }
                meter.network?.let {
                    Pill(
                        text = stringResource(CoreUiR.string.core_ui_mhz, it.channelWidth.totalWidthMhz),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            ArcGauge(
                progress = SignalStrength.quality(assessment.rssiDbm),
                colors = listOf(MaterialTheme.colorScheme.primary, strength.color()),
                size = 200.dp,
                strokeWidth = 16.dp,
                modifier = Modifier.padding(vertical = 12.dp),
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    AnimatedCounter(value = assessment.rssiDbm, style = MaterialTheme.typography.displayMedium, color = strength.color())
                    Text(
                        stringResource(R.string.signal_dbm),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.signal_snr_value, assessment.snrDb),
                        style = MaterialTheme.typography.titleMedium.tabularNumbers,
                    )
                }
            }
            Text(stringResource(strength.labelRes), style = MaterialTheme.typography.titleLarge, color = strength.color())
            Spacer(Modifier.height(8.dp))
            SnrSummary(assessment)
        }
    }
}

@Composable
private fun HistoryCard(meter: SignalMeter) {
    WifiDoctorCard(contentPadding = 16.dp) {
        SectionHeader(title = stringResource(R.string.signal_history_title), subtitle = stringResource(R.string.signal_history_subtitle))
        Spacer(Modifier.height(12.dp))
        SignalChart(meter.samples, meter.assessment.noiseFloorDbm, Modifier.fillMaxWidth().height(180.dp))
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Stat(
                stringResource(R.string.signal_stat_min),
                meter.minDbm?.let {
                    stringResource(CoreUiR.string.core_ui_dbm, it)
                },
                Modifier.weight(1f),
            )
            Stat(
                stringResource(R.string.signal_stat_average),
                meter.averageDbm?.let {
                    stringResource(CoreUiR.string.core_ui_dbm, it)
                },
                Modifier.weight(1f),
            )
            Stat(
                stringResource(R.string.signal_stat_max),
                meter.maxDbm?.let {
                    stringResource(CoreUiR.string.core_ui_dbm, it)
                },
                Modifier.weight(1f),
            )
            Stat(
                stringResource(R.string.signal_stat_wobble),
                meter.stabilityDb?.let { stringResource(R.string.signal_db_decimal, it) },
                Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun Stat(label: String, value: String?, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        Text(value ?: "–", style = MaterialTheme.typography.titleSmall.tabularNumbers, maxLines = 1)
    }
}

@Composable
private fun LinkCard(meter: SignalMeter) {
    val connected = meter.connected
    val assessment = meter.assessment
    val items = listOfNotNull(
        connected.rxLinkSpeedMbps?.let { stringResource(R.string.signal_link_download) to stringResource(R.string.signal_mbps, it) },
        connected.txLinkSpeedMbps?.let { stringResource(R.string.signal_link_upload) to stringResource(R.string.signal_mbps, it) },
        connected.linkSpeedMbps?.takeIf { connected.rxLinkSpeedMbps == null }?.let {
            stringResource(R.string.signal_link_speed) to stringResource(R.string.signal_mbps, it)
        },
        assessment.expectedLinkSpeedMbps?.let { stringResource(R.string.signal_link_expected) to stringResource(R.string.signal_mbps, it) },
        connected.maxLinkSpeedMbps?.let { stringResource(R.string.signal_link_max) to stringResource(R.string.signal_mbps, it) },
        assessment.strongestNeighbourDbm?.let {
            stringResource(R.string.signal_neighbour) to stringResource(CoreUiR.string.core_ui_dbm, it)
        },
    )
    if (items.isEmpty()) return
    WifiDoctorCard(contentPadding = 16.dp) {
        SectionHeader(title = stringResource(R.string.signal_link_title), subtitle = stringResource(R.string.signal_link_subtitle))
        Spacer(Modifier.height(12.dp))
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            maxItemsInEachRow = 3,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items.forEach { (label, value) -> Stat(label, value, Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun PlacementCard(onOpenSiteSurvey: () -> Unit, onOpenInterferenceCheck: () -> Unit) {
    WifiDoctorCard(contentPadding = 16.dp) {
        SectionHeader(title = stringResource(R.string.signal_placement_title))
        Spacer(Modifier.height(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Tip(Icons.AutoMirrored.Rounded.DirectionsWalk, stringResource(R.string.signal_placement_walk))
            Tip(Icons.Rounded.Router, stringResource(R.string.signal_placement_router))
            Tip(Icons.Rounded.Layers, stringResource(R.string.signal_placement_obstacles))
        }
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(onClick = onOpenSiteSurvey, modifier = Modifier.weight(1f)) {
                Icon(Icons.Rounded.Map, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.signal_open_survey), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            OutlinedButton(onClick = onOpenInterferenceCheck, modifier = Modifier.weight(1f)) {
                Icon(Icons.Rounded.Microwave, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.signal_open_interference), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
internal fun Tip(icon: ImageVector, text: String) {
    Row {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}
