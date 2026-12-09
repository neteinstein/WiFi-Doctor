package com.neteinstein.wifidoctor.feature.tracker

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.automirrored.rounded.TrendingFlat
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.PanTool
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.WifiFind
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.neteinstein.wifidoctor.core.designsystem.component.AnimatedCounter
import com.neteinstein.wifidoctor.core.designsystem.component.AuroraBackground
import com.neteinstein.wifidoctor.core.designsystem.component.EmptyState
import com.neteinstein.wifidoctor.core.designsystem.component.EnterAnimation
import com.neteinstein.wifidoctor.core.designsystem.component.Pill
import com.neteinstein.wifidoctor.core.designsystem.component.SectionHeader
import com.neteinstein.wifidoctor.core.designsystem.component.SignalBars
import com.neteinstein.wifidoctor.core.designsystem.component.WifiDoctorCard
import com.neteinstein.wifidoctor.core.designsystem.theme.WifiDoctorTheme
import com.neteinstein.wifidoctor.core.model.Proximity
import com.neteinstein.wifidoctor.core.model.SignalStrength
import com.neteinstein.wifidoctor.core.model.SignalTrack
import com.neteinstein.wifidoctor.core.model.SignalTrend
import com.neteinstein.wifidoctor.core.model.TrackingMode
import com.neteinstein.wifidoctor.core.model.WifiNetwork
import com.neteinstein.wifidoctor.core.ui.color
import com.neteinstein.wifidoctor.core.ui.displayName
import com.neteinstein.wifidoctor.core.ui.labelRes
import com.neteinstein.wifidoctor.feature.tracker.component.ProximityRadar
import com.neteinstein.wifidoctor.feature.tracker.component.SignalHistoryChart
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

private val CONTENT_MAX_WIDTH = 720.dp

@Composable
fun SignalTrackerRoute(
    bssid: String?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SignalTrackerViewModel = koinViewModel(key = "tracker-$bssid") { parametersOf(bssid) },
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LifecycleStartEffect(viewModel) {
        viewModel.onStart()
        onStopOrDispose { viewModel.onStop() }
    }
    // The shortcut only helps people who already enabled Developer options; it is not worth unlocking them for.
    val developerOptionsEnabled = remember(context) {
        Settings.Global.getInt(context.contentResolver, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) == 1
    }
    SignalTrackerScreen(
        state = state,
        onBack = onBack,
        modifier = modifier,
        onSelectAccessPoint = viewModel::selectAccessPoint,
        onChangeAccessPoint = viewModel::changeAccessPoint,
        onOpenDeveloperOptions = if (developerOptionsEnabled) context::openDeveloperOptions else null,
    )
}

private fun Context.openDeveloperOptions() {
    try {
        startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
        // The card already explains where the setting lives.
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SignalTrackerScreen(
    state: SignalTrackerUiState,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onSelectAccessPoint: (String) -> Unit = {},
    onChangeAccessPoint: () -> Unit = {},
    onOpenDeveloperOptions: (() -> Unit)? = null,
) {
    AuroraBackground(modifier = modifier.fillMaxSize()) {
        Scaffold(
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onBackground,
            contentWindowInsets = WindowInsets(0),
            topBar = {
                TopAppBar(
                    title = { Text(stringResource(R.string.tracker_title)) },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.tracker_back))
                        }
                    },
                    actions = {
                        AnimatedVisibility(visible = state is SignalTrackerUiState.Tracking) {
                            IconButton(onClick = onChangeAccessPoint) {
                                Icon(Icons.Rounded.SwapHoriz, contentDescription = stringResource(R.string.tracker_change))
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                )
            },
        ) { padding ->
            Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                AnimatedContent(targetState = state, contentKey = { it::class }, label = "trackerState") { target ->
                    when (target) {
                        is SignalTrackerUiState.Picking -> PickerContent(target, onSelectAccessPoint)
                        is SignalTrackerUiState.Tracking -> TrackingContent(target, onOpenDeveloperOptions)
                    }
                }
            }
        }
    }
}

@Composable
private fun PickerContent(state: SignalTrackerUiState.Picking, onSelect: (String) -> Unit) {
    LazyColumn(
        modifier = Modifier.widthIn(max = CONTENT_MAX_WIDTH).fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "intro") {
            Column(Modifier.padding(bottom = 4.dp)) {
                Text(stringResource(R.string.tracker_pick_title), style = MaterialTheme.typography.titleLarge)
                Text(
                    text = stringResource(R.string.tracker_pick_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (state.networks.isEmpty()) {
            item(key = "empty") {
                if (state.isLoading) {
                    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                } else {
                    EmptyState(
                        icon = Icons.Rounded.WifiFind,
                        title = stringResource(R.string.tracker_pick_empty_title),
                        message = stringResource(R.string.tracker_pick_empty_message),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
        items(state.networks, key = { it.bssid }) { network ->
            AccessPointRow(
                network = network,
                isConnected = network.bssid.equals(state.connectedBssid, ignoreCase = true),
                onClick = { onSelect(network.bssid) },
                modifier = Modifier.animateItem(),
            )
        }
    }
}

@Composable
private fun AccessPointRow(network: WifiNetwork, isConnected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val strength = network.signalStrength
    WifiDoctorCard(modifier = modifier.fillMaxWidth(), onClick = onClick, contentPadding = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SignalBars(bars = strength.bars, color = strength.color(), size = 24.dp)
            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                Text(network.displayName(), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    text = network.bssid,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Pill(text = stringResource(network.band.labelRes), color = network.band.color())
                if (isConnected) Pill(text = stringResource(R.string.tracker_pick_connected), color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable
private fun TrackingContent(state: SignalTrackerUiState.Tracking, onOpenDeveloperOptions: (() -> Unit)?) {
    val track = state.track
    Column(
        modifier = Modifier
            .widthIn(max = CONTENT_MAX_WIDTH)
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        AnimatedVisibility(visible = !state.isWifiEnabled) { WarningCard(Icons.Rounded.WifiOff, stringResource(R.string.tracker_wifi_off)) }
        AnimatedVisibility(visible = state.isWifiEnabled && !track.isInRange) {
            WarningCard(Icons.Rounded.WifiFind, stringResource(R.string.tracker_out_of_range))
        }
        EnterAnimation(index = 0) { TrackerHero(track) }
        EnterAnimation(index = 1) { StatsRow(track) }
        EnterAnimation(index = 2) {
            WifiDoctorCard(contentPadding = 16.dp) {
                SectionHeader(
                    title = stringResource(R.string.tracker_history_title),
                    subtitle = stringResource(R.string.tracker_history_subtitle),
                )
                Spacer(Modifier.height(12.dp))
                SignalHistoryChart(readings = track.readings, peakDbm = track.peakDbm, modifier = Modifier.fillMaxWidth().height(160.dp))
            }
        }
        AnimatedVisibility(visible = state.mode != null) {
            state.mode?.let { ModeCard(it, onOpenDeveloperOptions) }
        }
        EnterAnimation(index = 3) { TipsCard() }
    }
}

@Composable
private fun WarningCard(icon: ImageVector, text: String) {
    WifiDoctorCard(containerColor = MaterialTheme.colorScheme.errorContainer, contentPadding = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onErrorContainer)
            Spacer(Modifier.width(12.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onErrorContainer)
        }
    }
}

@Composable
private fun TrackerHero(track: SignalTrack) {
    val current = track.currentDbm
    val color = current?.let { SignalStrength.fromRssi(it).color() } ?: MaterialTheme.colorScheme.onSurfaceVariant
    WifiDoctorCard(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = track.ssid ?: track.network?.displayName() ?: track.bssid,
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = track.bssid,
                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                track.band?.let { Pill(text = stringResource(it.labelRes), color = it.color()) }
                track.channel?.let { Pill(text = stringResource(R.string.tracker_channel, it), color = MaterialTheme.colorScheme.tertiary) }
            }
            ProximityRadar(proximity = track.proximity, color = color, modifier = Modifier.padding(vertical = 8.dp).size(240.dp)) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (current != null) {
                        AnimatedCounter(value = current, style = MaterialTheme.typography.displayMedium, color = color)
                    } else {
                        Text("–", style = MaterialTheme.typography.displayMedium, color = color)
                    }
                    Text(
                        stringResource(R.string.tracker_dbm),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            AnimatedContent(targetState = track.proximity, label = "proximity") { proximity ->
                Text(
                    text = stringResource(proximity?.labelRes ?: R.string.tracker_waiting),
                    style = MaterialTheme.typography.titleLarge,
                    color = color,
                )
            }
            Spacer(Modifier.height(8.dp))
            AnimatedContent(targetState = track.trend, label = "trend") { trend -> TrendPill(trend) }
        }
    }
}

@Composable
private fun TrendPill(trend: SignalTrend) {
    val colors = WifiDoctorTheme.extendedColors
    val (icon, color, label) = when (trend) {
        SignalTrend.CLOSER -> Triple(Icons.AutoMirrored.Rounded.TrendingUp, colors.congestionLow, R.string.tracker_trend_closer)

        SignalTrend.FURTHER -> Triple(Icons.AutoMirrored.Rounded.TrendingDown, colors.congestionHigh, R.string.tracker_trend_further)

        SignalTrend.STEADY -> Triple(
            Icons.AutoMirrored.Rounded.TrendingFlat,
            MaterialTheme.colorScheme.onSurfaceVariant,
            R.string.tracker_trend_steady,
        )

        SignalTrend.UNKNOWN -> Triple(
            Icons.AutoMirrored.Rounded.DirectionsWalk,
            MaterialTheme.colorScheme.primary,
            R.string.tracker_trend_unknown,
        )
    }
    Pill(text = stringResource(label), color = color, icon = icon)
}

@Composable
private fun StatsRow(track: SignalTrack) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Stat(
            stringResource(R.string.tracker_now),
            track.currentDbm?.let {
                stringResource(R.string.tracker_dbm_value, it)
            },
            Modifier.weight(1f),
        )
        Stat(
            stringResource(R.string.tracker_peak),
            track.peakDbm?.let {
                stringResource(R.string.tracker_dbm_value, it)
            },
            Modifier.weight(1f),
        )
        Stat(stringResource(R.string.tracker_readings), track.readings.size.toString(), Modifier.weight(1f))
    }
}

@Composable
private fun Stat(label: String, value: String?, modifier: Modifier = Modifier) {
    WifiDoctorCard(modifier = modifier, contentPadding = 14.dp) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        Text(value ?: "–", style = MaterialTheme.typography.titleMedium, maxLines = 1)
    }
}

@Composable
private fun ModeCard(mode: TrackingMode, onOpenDeveloperOptions: (() -> Unit)?) {
    WifiDoctorCard(contentPadding = 16.dp) {
        Row {
            Icon(
                imageVector = if (mode == TrackingMode.THROTTLED_SCANS) Icons.Rounded.HourglassTop else Icons.Rounded.Bolt,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.width(12.dp))
            Text(
                text = stringResource(
                    when (mode) {
                        TrackingMode.CONNECTED -> R.string.tracker_mode_connected
                        TrackingMode.FAST_SCANS -> R.string.tracker_mode_fast
                        TrackingMode.THROTTLED_SCANS -> R.string.tracker_mode_throttled
                    },
                ),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        if (mode == TrackingMode.THROTTLED_SCANS && onOpenDeveloperOptions != null) {
            Spacer(Modifier.height(12.dp))
            OutlinedButton(onClick = onOpenDeveloperOptions, modifier = Modifier.padding(start = 36.dp)) {
                Text(stringResource(R.string.tracker_developer_options))
                Spacer(Modifier.width(6.dp))
                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(14.dp))
            }
        }
    }
}

@Composable
private fun TipsCard() {
    WifiDoctorCard(contentPadding = 16.dp) {
        SectionHeader(title = stringResource(R.string.tracker_tips_title))
        Spacer(Modifier.height(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Tip(Icons.AutoMirrored.Rounded.DirectionsWalk, stringResource(R.string.tracker_tip_slow))
            Tip(Icons.Rounded.PanTool, stringResource(R.string.tracker_tip_hold))
            Tip(Icons.Rounded.Layers, stringResource(R.string.tracker_tip_walls))
        }
    }
}

@Composable
private fun Tip(icon: ImageVector, text: String) {
    Row {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}

private val Proximity.labelRes: Int
    get() = when (this) {
        Proximity.RIGHT_HERE -> R.string.tracker_proximity_right_here
        Proximity.VERY_CLOSE -> R.string.tracker_proximity_very_close
        Proximity.CLOSE -> R.string.tracker_proximity_close
        Proximity.SAME_AREA -> R.string.tracker_proximity_same_area
        Proximity.FAR -> R.string.tracker_proximity_far
        Proximity.VERY_FAR -> R.string.tracker_proximity_very_far
    }
