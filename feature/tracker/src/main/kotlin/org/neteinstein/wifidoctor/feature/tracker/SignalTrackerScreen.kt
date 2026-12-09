package org.neteinstein.wifidoctor.feature.tracker

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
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
import androidx.compose.material.icons.automirrored.rounded.BluetoothSearching
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.automirrored.rounded.TrendingFlat
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.BluetoothDisabled
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.PanTool
import androidx.compose.material.icons.rounded.Straighten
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
import androidx.compose.runtime.Immutable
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
import kotlin.math.roundToInt
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf
import org.neteinstein.wifidoctor.core.designsystem.component.AnimatedCounter
import org.neteinstein.wifidoctor.core.designsystem.component.AuroraBackground
import org.neteinstein.wifidoctor.core.designsystem.component.EmptyState
import org.neteinstein.wifidoctor.core.designsystem.component.EnterAnimation
import org.neteinstein.wifidoctor.core.designsystem.component.Pill
import org.neteinstein.wifidoctor.core.designsystem.component.SectionHeader
import org.neteinstein.wifidoctor.core.designsystem.component.SignalBars
import org.neteinstein.wifidoctor.core.designsystem.component.WifiDoctorCard
import org.neteinstein.wifidoctor.core.designsystem.theme.WifiDoctorTheme
import org.neteinstein.wifidoctor.core.model.BluetoothStatus
import org.neteinstein.wifidoctor.core.model.Proximity
import org.neteinstein.wifidoctor.core.model.RangeMeasurement
import org.neteinstein.wifidoctor.core.model.RangingState
import org.neteinstein.wifidoctor.core.model.SignalSeries
import org.neteinstein.wifidoctor.core.model.SignalStrength
import org.neteinstein.wifidoctor.core.model.SignalTrack
import org.neteinstein.wifidoctor.core.model.SignalTrend
import org.neteinstein.wifidoctor.core.model.TrackingMode
import org.neteinstein.wifidoctor.core.model.WifiNetwork
import org.neteinstein.wifidoctor.core.ui.color
import org.neteinstein.wifidoctor.core.ui.component.rememberBluetoothScanPermissionRequest
import org.neteinstein.wifidoctor.core.ui.component.rememberWifiRangingPermissionRequest
import org.neteinstein.wifidoctor.core.ui.displayName
import org.neteinstein.wifidoctor.core.ui.labelRes
import org.neteinstein.wifidoctor.feature.tracker.component.ProximityRadar
import org.neteinstein.wifidoctor.feature.tracker.component.SignalHistoryChart

internal val CONTENT_MAX_WIDTH = 720.dp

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
    val requestBluetooth = rememberBluetoothScanPermissionRequest(onResult = viewModel::onPermissionResult)
    val requestRanging = rememberWifiRangingPermissionRequest(onResult = viewModel::onPermissionResult)
    SignalTrackerScreen(
        state = state,
        onBack = onBack,
        modifier = modifier,
        actions = SignalTrackerActions(
            onSelectTab = viewModel::selectTab,
            onSelectAccessPoint = viewModel::selectAccessPoint,
            onSelectBluetoothDevice = viewModel::selectBluetoothDevice,
            onChangeTarget = viewModel::changeTarget,
            onOpenDeveloperOptions = if (developerOptionsEnabled) context::openDeveloperOptions else null,
            onAllowBluetooth = requestBluetooth,
            onOpenBluetoothSettings = context::openBluetoothSettings,
            onAllowRanging = requestRanging,
        ),
    )
}

/** Everything the tracker screens can ask for, so they stay stateless and previewable. */
@Immutable
internal data class SignalTrackerActions(
    val onSelectTab: (TrackerTab) -> Unit = {},
    val onSelectAccessPoint: (String) -> Unit = {},
    val onSelectBluetoothDevice: (String) -> Unit = {},
    val onChangeTarget: () -> Unit = {},
    val onOpenDeveloperOptions: (() -> Unit)? = null,
    val onAllowBluetooth: () -> Unit = {},
    val onOpenBluetoothSettings: () -> Unit = {},
    val onAllowRanging: () -> Unit = {},
)

private fun Context.openDeveloperOptions() = openSettings(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)

private fun Context.openBluetoothSettings() = openSettings(Settings.ACTION_BLUETOOTH_SETTINGS)

private fun Context.openSettings(action: String) {
    try {
        startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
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
    actions: SignalTrackerActions = SignalTrackerActions(),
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
                        AnimatedVisibility(visible = state !is SignalTrackerUiState.Picking) {
                            IconButton(onClick = actions.onChangeTarget) {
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
                        is SignalTrackerUiState.Picking -> PickerContent(target, actions)
                        is SignalTrackerUiState.Tracking -> TrackingContent(target, actions)
                        is SignalTrackerUiState.TrackingBluetooth -> BluetoothTrackingContent(target)
                    }
                }
            }
        }
    }
}

@Composable
private fun TrackingContent(state: SignalTrackerUiState.Tracking, actions: SignalTrackerActions) {
    val track = state.track
    TrackingColumn {
        AnimatedVisibility(visible = !state.isWifiEnabled) { WarningCard(Icons.Rounded.WifiOff, stringResource(R.string.tracker_wifi_off)) }
        AnimatedVisibility(visible = state.isWifiEnabled && !track.isInRange) {
            WarningCard(Icons.Rounded.WifiFind, stringResource(R.string.tracker_out_of_range))
        }
        EnterAnimation(index = 0) {
            TrackerHero(
                series = track,
                title = track.ssid ?: track.network?.displayName() ?: track.bssid,
                subtitle = track.bssid,
                pills = {
                    track.band?.let { Pill(text = stringResource(it.labelRes), color = it.color()) }
                    track.channel?.let {
                        Pill(text = stringResource(R.string.tracker_channel, it), color = MaterialTheme.colorScheme.tertiary)
                    }
                },
                extra = { (state.ranging as? RangingState.Measuring)?.let { DistanceReadout(it.latest) } },
            )
        }
        AnimatedVisibility(visible = state.ranging == RangingState.NeedsPermission) {
            ActionCard(
                icon = Icons.Rounded.Straighten,
                title = stringResource(R.string.tracker_rtt_title),
                body = stringResource(R.string.tracker_rtt_body),
                action = stringResource(R.string.tracker_rtt_allow),
                onAction = actions.onAllowRanging,
            )
        }
        EnterAnimation(index = 1) { StatsRow(track) }
        EnterAnimation(index = 2) { HistoryCard(track) }
        AnimatedVisibility(visible = state.mode != null) {
            state.mode?.let { ModeCard(it, actions.onOpenDeveloperOptions) }
        }
        EnterAnimation(index = 3) { TipsCard() }
    }
}

@Composable
private fun BluetoothTrackingContent(state: SignalTrackerUiState.TrackingBluetooth) {
    val track = state.track
    val ready = state.bluetoothStatus == BluetoothStatus.READY
    TrackingColumn {
        AnimatedVisibility(visible = !ready) {
            WarningCard(Icons.Rounded.BluetoothDisabled, stringResource(R.string.tracker_bt_unavailable))
        }
        AnimatedVisibility(visible = ready && !track.isInRange) {
            WarningCard(Icons.AutoMirrored.Rounded.BluetoothSearching, stringResource(R.string.tracker_bt_out_of_range))
        }
        EnterAnimation(index = 0) {
            TrackerHero(
                series = track,
                title = track.device?.title() ?: track.address,
                subtitle = track.address,
                pills = {
                    Pill(text = stringResource(R.string.tracker_tab_bluetooth), color = MaterialTheme.colorScheme.primary)
                    track.device?.manufacturer?.let { Pill(text = it, color = MaterialTheme.colorScheme.tertiary) }
                },
            )
        }
        EnterAnimation(index = 1) { StatsRow(track) }
        EnterAnimation(index = 2) { HistoryCard(track) }
        EnterAnimation(index = 3) {
            WifiDoctorCard(contentPadding = 16.dp) {
                Row {
                    Icon(Icons.Rounded.Bolt, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(12.dp))
                    Text(stringResource(R.string.tracker_mode_bluetooth), style = MaterialTheme.typography.bodyMedium)
                }
                Spacer(Modifier.height(12.dp))
                Note(stringResource(R.string.tracker_bt_address_note))
            }
        }
        EnterAnimation(index = 4) { TipsCard() }
    }
}

@Composable
private fun TrackingColumn(content: @Composable ColumnScope.() -> Unit) {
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
private fun HistoryCard(series: SignalSeries) {
    WifiDoctorCard(contentPadding = 16.dp) {
        SectionHeader(
            title = stringResource(R.string.tracker_history_title),
            subtitle = stringResource(R.string.tracker_history_subtitle),
        )
        Spacer(Modifier.height(12.dp))
        SignalHistoryChart(readings = series.readings, peakDbm = series.peakDbm, modifier = Modifier.fillMaxWidth().height(160.dp))
    }
}

/** The Wi-Fi RTT distance, under the proximity label: metres are what people actually want. */
@Composable
private fun DistanceReadout(measurement: RangeMeasurement?) {
    AnimatedContent(targetState = measurement == null, label = "distance") { measuring ->
        Column(Modifier.padding(top = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (measuring || measurement == null) {
                Text(
                    stringResource(R.string.tracker_distance_measuring),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                val meters = measurement.distanceMeters
                Text(
                    text = if (meters < WHOLE_METERS_FROM) {
                        stringResource(R.string.tracker_distance, meters)
                    } else {
                        stringResource(R.string.tracker_distance_whole, meters.roundToInt())
                    },
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    stringResource(R.string.tracker_distance_error, measurement.errorMeters),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private const val WHOLE_METERS_FROM = 10.0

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
private fun TrackerHero(
    series: SignalSeries,
    title: String,
    subtitle: String,
    pills: @Composable RowScope.() -> Unit,
    extra: @Composable () -> Unit = {},
) {
    val current = series.currentDbm
    val proximity = series.proximity
    val color = proximity?.color() ?: MaterialTheme.colorScheme.onSurfaceVariant
    WifiDoctorCard(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), content = pills)
            ProximityRadar(proximity = proximity, color = color, modifier = Modifier.padding(vertical = 8.dp).size(240.dp)) {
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
            AnimatedContent(targetState = proximity, label = "proximity") { proximity ->
                Text(
                    text = stringResource(proximity?.labelRes ?: R.string.tracker_waiting),
                    style = MaterialTheme.typography.titleLarge,
                    color = color,
                )
            }
            extra()
            Spacer(Modifier.height(8.dp))
            AnimatedContent(targetState = series.trend, label = "trend") { trend -> TrendPill(trend) }
        }
    }
}

/** Colours follow how near it is, so Wi-Fi and Bluetooth (weaker radios) read the same way. */
@Composable
private fun Proximity.color() = when (this) {
    Proximity.RIGHT_HERE, Proximity.VERY_CLOSE -> SignalStrength.EXCELLENT
    Proximity.CLOSE -> SignalStrength.GOOD
    Proximity.SAME_AREA -> SignalStrength.FAIR
    Proximity.FAR, Proximity.VERY_FAR -> SignalStrength.WEAK
}.color()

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
private fun StatsRow(track: SignalSeries) {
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
