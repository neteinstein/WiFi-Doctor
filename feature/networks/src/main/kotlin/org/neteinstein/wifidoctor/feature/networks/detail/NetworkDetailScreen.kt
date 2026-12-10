package org.neteinstein.wifidoctor.feature.networks.detail

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf
import org.neteinstein.wifidoctor.core.designsystem.component.AnimatedCounter
import org.neteinstein.wifidoctor.core.designsystem.component.ArcGauge
import org.neteinstein.wifidoctor.core.designsystem.component.AuroraBackground
import org.neteinstein.wifidoctor.core.designsystem.component.EmptyState
import org.neteinstein.wifidoctor.core.designsystem.component.EnterAnimation
import org.neteinstein.wifidoctor.core.designsystem.component.Pill
import org.neteinstein.wifidoctor.core.designsystem.component.SectionHeader
import org.neteinstein.wifidoctor.core.designsystem.component.WifiDoctorCard
import org.neteinstein.wifidoctor.core.designsystem.theme.tabularNumbers
import org.neteinstein.wifidoctor.core.domain.usecase.NetworkWithNeighbours
import org.neteinstein.wifidoctor.core.model.OptimizationTip
import org.neteinstein.wifidoctor.core.model.SignalStrength
import org.neteinstein.wifidoctor.core.model.WifiNetwork
import org.neteinstein.wifidoctor.core.ui.R as CoreUiR
import org.neteinstein.wifidoctor.core.ui.color
import org.neteinstein.wifidoctor.core.ui.component.OptimizationTipCard
import org.neteinstein.wifidoctor.core.ui.component.SignalInsightCard
import org.neteinstein.wifidoctor.core.ui.component.SpectrumChart
import org.neteinstein.wifidoctor.core.ui.component.SpectrumLayer
import org.neteinstein.wifidoctor.core.ui.component.SpectrumOverlays
import org.neteinstein.wifidoctor.core.ui.displayName
import org.neteinstein.wifidoctor.core.ui.labelRes
import org.neteinstein.wifidoctor.core.ui.networkColor
import org.neteinstein.wifidoctor.core.ui.sharedBoundsIfAvailable
import org.neteinstein.wifidoctor.core.ui.standardLabel
import org.neteinstein.wifidoctor.feature.networks.R

private val CONTENT_MAX_WIDTH = 720.dp

@Composable
fun NetworkDetailRoute(
    bssid: String,
    onBack: () -> Unit,
    onTrackSignal: () -> Unit,
    onOpenDevices: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: NetworkDetailViewModel = koinViewModel(key = bssid) { parametersOf(bssid) },
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    NetworkDetailScreen(
        bssid = bssid,
        state = state,
        onBack = onBack,
        modifier = modifier,
        onOwnedChange = viewModel::setOwned,
        onTrackSignal = onTrackSignal,
        onOpenDevices = onOpenDevices,
    )
}

@Composable
internal fun NetworkDetailScreen(
    bssid: String,
    state: NetworkDetailUiState,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onOwnedChange: (Boolean) -> Unit = {},
    onTrackSignal: () -> Unit = {},
    onOpenDevices: () -> Unit = {},
) {
    AuroraBackground(modifier = modifier.fillMaxSize()) {
        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0),
            topBar = {
                TopAppBar(
                    title = {
                        val title = (state as? NetworkDetailUiState.Content)?.details?.network?.displayName() ?: bssid
                        Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.network_detail_back))
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                )
            },
        ) { padding ->
            Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                // Keyed by state type: new scan data updates the content in place instead of cross-fading.
                AnimatedContent(targetState = state, contentKey = { it::class }, label = "detailState") { target ->
                    when (target) {
                        NetworkDetailUiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }

                        NetworkDetailUiState.NotFound -> EmptyState(
                            icon = Icons.Rounded.WifiOff,
                            title = stringResource(R.string.network_detail_not_found_title),
                            message = stringResource(R.string.network_detail_not_found_message),
                            modifier = Modifier.fillMaxWidth(),
                        )

                        is NetworkDetailUiState.Content -> DetailContent(target, onOwnedChange, onTrackSignal, onOpenDevices)
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailContent(
    state: NetworkDetailUiState.Content,
    onOwnedChange: (Boolean) -> Unit,
    onTrackSignal: () -> Unit,
    onOpenDevices: () -> Unit,
) {
    val details = state.details
    val network = details.network
    Column(
        modifier = Modifier
            .widthIn(max = CONTENT_MAX_WIDTH)
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        AnimatedVisibility(visible = state.isOutOfRange) {
            WifiDoctorCard(containerColor = MaterialTheme.colorScheme.errorContainer) {
                Text(
                    text = stringResource(R.string.network_detail_not_found_message),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
        }
        EnterAnimation(index = 0) { SignalHero(network, state.isConnected, onTrackSignal, onOpenDevices) }
        state.assessment?.let { assessment ->
            EnterAnimation(index = 1) { SignalQualityCard(assessment, state.isConnected) }
            // Advice is about the user's own link: only for the access point they are connected to.
            if (state.isConnected) {
                assessment.insights.forEach { insight -> EnterAnimation(index = 1) { SignalInsightCard(insight) } }
            }
        }
        EnterAnimation(index = 1) { OwnershipCard(isOwned = state.isOwned, onOwnedChange = onOwnedChange) }
        state.tips.forEach { tip ->
            AnimatedVisibility(visible = state.isOwned) { OptimizationTipCard(tip = tip, showNetworkName = false) }
        }
        EnterAnimation(index = 2) { InfoCard(network) }
        network.beacon?.let { beacon -> EnterAnimation(index = 2) { AccessPointCard(beacon) } }
        if (details.sameNameNetworks.isNotEmpty()) EnterAnimation(index = 3) { SameNameCard(details.sameNameNetworks) }
        EnterAnimation(index = 3) {
            WifiDoctorCard(contentPadding = 16.dp) {
                SectionHeader(
                    title = stringResource(R.string.network_detail_spectrum_title),
                    subtitle = stringResource(R.string.network_detail_spectrum_subtitle, stringResource(network.band.labelRes)),
                )
                Spacer(Modifier.height(12.dp))
                SpectrumChart(
                    band = network.band,
                    networks = details.bandNetworks,
                    highlightedBssid = network.bssid,
                    overlays = SpectrumOverlays(
                        ownedBssids = state.ownedBssids,
                        suggestedMoves = state.tips.filterIsInstance<OptimizationTip.Move>(),
                        visible = setOf(SpectrumLayer.MY_NETWORKS, SpectrumLayer.SUGGESTED_MOVES),
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        EnterAnimation(index = 4) { InterferenceCard(details) }
        network.beacon?.elements?.takeIf { it.isNotEmpty() }?.let { EnterAnimation(index = 5) { FrameInspectorCard(it) } }
    }
}

/** Whether the user controls this network: only then does WiFi Doctor suggest changing its settings. */
@Composable
private fun OwnershipCard(isOwned: Boolean, onOwnedChange: (Boolean) -> Unit) {
    val container by animateColorAsState(
        if (isOwned) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
        label = "ownershipCard",
    )
    WifiDoctorCard(
        containerColor = container,
        contentPadding = 16.dp,
        modifier = Modifier.toggleable(value = isOwned, role = Role.Switch, onValueChange = onOwnedChange),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Home, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                Text(stringResource(R.string.network_detail_owned_title), style = MaterialTheme.typography.titleMedium)
                Text(
                    text = stringResource(if (isOwned) R.string.network_detail_owned_on else R.string.network_detail_owned_off),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            // The whole card toggles; the switch only mirrors the state.
            Switch(checked = isOwned, onCheckedChange = null)
        }
    }
}

@Composable
private fun SignalHero(network: WifiNetwork, isConnected: Boolean, onTrackSignal: () -> Unit, onOpenDevices: () -> Unit) {
    val strength = network.signalStrength
    WifiDoctorCard(modifier = Modifier.fillMaxWidth().sharedBoundsIfAvailable("network-card-${network.bssid}")) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            ArcGauge(
                progress = SignalStrength.quality(network.rssiDbm),
                colors = listOf(networkColor(network.bssid), strength.color()),
                size = 168.dp,
                strokeWidth = 14.dp,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    AnimatedCounter(value = network.rssiDbm, style = MaterialTheme.typography.displaySmall, color = strength.color())
                    Text("dBm", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Text(
                text = stringResource(strength.labelRes),
                style = MaterialTheme.typography.titleMedium,
                color = strength.color(),
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = network.displayName(),
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = network.bssid,
                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (isConnected) {
                Spacer(Modifier.height(8.dp))
                Pill(
                    text = stringResource(R.string.network_detail_connected),
                    color = MaterialTheme.colorScheme.primary,
                    icon = Icons.Rounded.Link,
                )
            }
            Spacer(Modifier.height(12.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilledTonalButton(onClick = onTrackSignal) {
                    Icon(Icons.Rounded.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.network_detail_track_signal))
                }
                // Only the network the phone is on can be swept for devices.
                if (isConnected) {
                    OutlinedButton(onClick = onOpenDevices) {
                        Icon(Icons.Rounded.Devices, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.network_detail_devices))
                    }
                }
            }
        }
    }
}

@Composable
private fun InfoCard(network: WifiNetwork) {
    val primaryRange = network.occupiedRanges.first()
    val occupied = network.occupiedRanges.joinToString("\n") { range ->
        "${range.startMhz} – ${range.endMhz} MHz"
    }
    val items = listOf(
        stringResource(R.string.network_detail_band) to stringResource(network.band.labelRes),
        stringResource(R.string.network_detail_channel) to network.channel.toString(),
        stringResource(R.string.network_detail_width) to stringResource(CoreUiR.string.core_ui_mhz, network.channelWidth.totalWidthMhz),
        stringResource(R.string.network_detail_frequency) to stringResource(CoreUiR.string.core_ui_mhz, network.frequencyMhz),
        stringResource(R.string.network_detail_occupied) to occupied.ifBlank { "${primaryRange.startMhz} – ${primaryRange.endMhz} MHz" },
        stringResource(R.string.network_detail_security) to stringResource(network.security.labelRes),
        stringResource(R.string.network_detail_standard) to standardLabel(network.standard, network.band),
    )
    WifiDoctorCard {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            maxItemsInEachRow = 2,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            items.forEach { (label, value) ->
                Column(Modifier.weight(1f)) {
                    Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(value, style = MaterialTheme.typography.titleMedium.tabularNumbers)
                }
            }
        }
    }
}

@Composable
private fun InterferenceCard(details: NetworkWithNeighbours) {
    val overlapping = details.overlappingNetworks
    WifiDoctorCard {
        SectionHeader(
            title = stringResource(R.string.network_detail_overlap_title),
            subtitle = pluralStringResource(R.plurals.network_detail_overlap_subtitle, overlapping.size, overlapping.size),
        )
        Spacer(Modifier.height(12.dp))
        if (overlapping.isEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(stringResource(R.string.network_detail_no_overlap), style = MaterialTheme.typography.bodyMedium)
            }
        } else {
            overlapping.forEachIndexed { index, other ->
                if (index >
                    0
                ) {
                    HorizontalDivider(
                        Modifier.padding(vertical = 8.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.size(10.dp).background(networkColor(other.bssid), CircleShape))
                    Column(Modifier.weight(1f)) {
                        Text(
                            other.displayName(),
                            style = MaterialTheme.typography.bodyLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = stringResource(CoreUiR.string.core_ui_channel_long, other.channel) + " · " +
                                stringResource(CoreUiR.string.core_ui_mhz, other.channelWidth.totalWidthMhz),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        text = stringResource(CoreUiR.string.core_ui_dbm, other.rssiDbm),
                        style = MaterialTheme.typography.labelLarge.tabularNumbers,
                        color = other.signalStrength.color(),
                    )
                }
            }
        }
    }
}
