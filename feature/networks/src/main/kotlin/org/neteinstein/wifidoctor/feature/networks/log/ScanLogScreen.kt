package org.neteinstein.wifidoctor.feature.networks.log

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.koin.compose.viewmodel.koinViewModel
import org.neteinstein.wifidoctor.core.designsystem.component.AuroraBackground
import org.neteinstein.wifidoctor.core.designsystem.component.Pill
import org.neteinstein.wifidoctor.core.designsystem.component.WifiDoctorCard
import org.neteinstein.wifidoctor.core.designsystem.theme.WifiDoctorTheme
import org.neteinstein.wifidoctor.core.designsystem.theme.tabularNumbers
import org.neteinstein.wifidoctor.core.model.ScanLogEntry
import org.neteinstein.wifidoctor.core.model.WifiBand
import org.neteinstein.wifidoctor.core.ui.LocalCurrentTimeMillis
import org.neteinstein.wifidoctor.core.ui.color
import org.neteinstein.wifidoctor.core.ui.displayName
import org.neteinstein.wifidoctor.core.ui.labelRes
import org.neteinstein.wifidoctor.feature.networks.R

private val CONTENT_MAX_WIDTH = 720.dp
private const val MAX_LINES_PER_KIND = 6
private const val SECONDS_PER_MINUTE = 60
private const val MILLIS_PER_SECOND = 1_000

@Composable
fun ScanLogRoute(onBack: () -> Unit, modifier: Modifier = Modifier, viewModel: ScanLogViewModel = koinViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val throttled = stringResource(R.string.networks_scan_throttled)
    LifecycleStartEffect(viewModel) {
        viewModel.onScan()
        onStopOrDispose { }
    }
    LaunchedEffect(viewModel) {
        viewModel.event.collect { event ->
            when (event) {
                ScanLogEvent.Throttled -> snackbarHostState.showSnackbar(throttled)
            }
        }
    }
    ScanLogScreen(state = state, onBack = onBack, modifier = modifier, onScan = viewModel::onScan, snackbarHostState = snackbarHostState)
}

@Composable
internal fun ScanLogScreen(
    state: ScanLogUiState,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onScan: () -> Unit = {},
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    AuroraBackground(modifier = modifier.fillMaxSize()) {
        @OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
        Scaffold(
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onBackground,
            contentWindowInsets = WindowInsets(0),
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    title = { Text(stringResource(R.string.scan_log_title)) },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.network_detail_back))
                        }
                    },
                    actions = {
                        IconButton(onClick = onScan) {
                            Icon(Icons.Rounded.Refresh, contentDescription = stringResource(R.string.scan_log_scan))
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                )
            },
        ) { padding ->
            Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                LazyColumn(
                    modifier = Modifier.widthIn(max = CONTENT_MAX_WIDTH).fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item(key = "intro") { IntroCard() }
                    if (state.entries.isEmpty()) {
                        item(key = "waiting") {
                            Row(Modifier.fillMaxWidth().padding(24.dp), horizontalArrangement = Arrangement.Center) {
                                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(12.dp))
                                Text(stringResource(R.string.scan_log_waiting), style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                    items(state.entries, key = { it.timeMillis }) { entry ->
                        EntryCard(entry, isFirst = entry === state.entries.last(), modifier = Modifier.animateItem())
                    }
                }
            }
        }
    }
}

@Composable
private fun IntroCard() {
    WifiDoctorCard(contentPadding = 16.dp) {
        Row {
            Icon(Icons.Rounded.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(12.dp))
            Text(stringResource(R.string.scan_log_intro), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun EntryCard(entry: ScanLogEntry, isFirst: Boolean, modifier: Modifier = Modifier) {
    val now = LocalCurrentTimeMillis.current()
    val seconds = ((now - entry.timeMillis) / MILLIS_PER_SECOND).coerceAtLeast(0).toInt()
    WifiDoctorCard(modifier = modifier, contentPadding = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.scan_log_ago, seconds / SECONDS_PER_MINUTE, seconds % SECONDS_PER_MINUTE),
                style = MaterialTheme.typography.titleMedium.tabularNumbers,
                modifier = Modifier.weight(1f),
            )
            Text(
                pluralStringResource(R.plurals.scan_log_networks, entry.networkCount, entry.networkCount),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            WifiBand.entries.forEach { band ->
                entry.countsByBand[band]?.let { count ->
                    Pill(text = stringResource(R.string.scan_log_band_count, stringResource(band.labelRes), count), color = band.color())
                }
            }
        }
        when {
            isFirst -> Note(stringResource(R.string.scan_log_first))
            !entry.hasChanges -> Note(stringResource(R.string.scan_log_no_changes))
            else -> Changes(entry)
        }
    }
}

@Composable
private fun Note(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 8.dp),
    )
}

@Composable
private fun Changes(entry: ScanLogEntry) {
    val colors = WifiDoctorTheme.extendedColors
    val (stronger, weaker) = entry.signalChanges.map { it.network to it.previousDbm }.partition { (network, before) ->
        network.rssiDbm >
            before
    }
    Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Lines(entry.appeared, Icons.Rounded.AddCircleOutline, colors.congestionLow) { network ->
            stringResource(R.string.scan_log_appeared, network.displayName(), network.channel, network.rssiDbm)
        }
        Lines(entry.disappeared, Icons.Rounded.RemoveCircleOutline, colors.congestionSevere) { network ->
            stringResource(R.string.scan_log_disappeared, network.displayName(), network.channel)
        }
        Lines(stronger, Icons.AutoMirrored.Rounded.TrendingUp, colors.congestionLow) { (network, before) ->
            stringResource(R.string.scan_log_signal, network.displayName(), before, network.rssiDbm)
        }
        Lines(weaker, Icons.AutoMirrored.Rounded.TrendingDown, colors.congestionHigh) { (network, before) ->
            stringResource(R.string.scan_log_signal, network.displayName(), before, network.rssiDbm)
        }
    }
}

/** One line per item, capped so a busy scan stays readable. */
@Composable
private fun <T> Lines(items: List<T>, icon: ImageVector, color: Color, text: @Composable (T) -> String) {
    items.take(MAX_LINES_PER_KIND).forEach { item ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(8.dp))
            Text(text(item), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
    val more = items.size - MAX_LINES_PER_KIND
    if (more > 0) {
        Text(
            pluralStringResource(R.plurals.scan_log_more, more, more),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 24.dp),
        )
    }
}
