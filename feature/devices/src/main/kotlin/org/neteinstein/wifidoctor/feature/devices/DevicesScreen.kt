package org.neteinstein.wifidoctor.feature.devices

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.DevicesOther
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Tablet
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.math.roundToInt
import org.koin.compose.viewmodel.koinViewModel
import org.neteinstein.wifidoctor.core.designsystem.component.AnimatedCounter
import org.neteinstein.wifidoctor.core.designsystem.component.AuroraBackground
import org.neteinstein.wifidoctor.core.designsystem.component.EmptyState
import org.neteinstein.wifidoctor.core.designsystem.component.Pill
import org.neteinstein.wifidoctor.core.designsystem.component.SectionHeader
import org.neteinstein.wifidoctor.core.designsystem.component.WifiDoctorCard
import org.neteinstein.wifidoctor.core.model.DeviceScan
import org.neteinstein.wifidoctor.core.model.DeviceScanStatus
import org.neteinstein.wifidoctor.core.model.DeviceType
import org.neteinstein.wifidoctor.core.model.DiscoverySource
import org.neteinstein.wifidoctor.core.model.LocalSubnet
import org.neteinstein.wifidoctor.core.model.NetworkDevice
import org.neteinstein.wifidoctor.core.model.intToIpv4
import org.neteinstein.wifidoctor.core.model.ipv4ToInt
import org.neteinstein.wifidoctor.core.ui.component.rememberLocalNetworkAccessRequest

private val CONTENT_MAX_WIDTH = 720.dp

@Composable
fun DevicesRoute(
    onBack: () -> Unit,
    onOpenSignalTracker: () -> Unit,
    onOpenRouter: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: DevicesViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LifecycleStartEffect(viewModel) {
        viewModel.onStart()
        onStopOrDispose { }
    }
    DevicesScreen(
        state = state,
        onBack = onBack,
        modifier = modifier,
        onRescan = viewModel::rescan,
        onAllowLocalNetwork = rememberLocalNetworkAccessRequest(onResult = viewModel::rescan),
        onOpenSignalTracker = onOpenSignalTracker,
        onOpenRouter = onOpenRouter,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DevicesScreen(
    state: DevicesUiState,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onRescan: () -> Unit = {},
    onAllowLocalNetwork: () -> Unit = {},
    onOpenSignalTracker: () -> Unit = {},
    onOpenRouter: () -> Unit = {},
) {
    AuroraBackground(modifier = modifier.fillMaxSize()) {
        Scaffold(
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onBackground,
            contentWindowInsets = WindowInsets(0),
            topBar = {
                TopAppBar(
                    title = { Text(stringResource(R.string.devices_title)) },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.devices_back))
                        }
                    },
                    actions = {
                        IconButton(onClick = onRescan, enabled = !state.isScanning) {
                            Icon(Icons.Rounded.Refresh, contentDescription = stringResource(R.string.devices_rescan))
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                )
            },
        ) { padding ->
            Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                val scan = state.scan
                AnimatedContent(targetState = scan?.status, label = "devicesStatus") { status ->
                    when (status) {
                        null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }

                        DeviceScanStatus.NOT_ON_WIFI -> EmptyState(
                            icon = Icons.Rounded.WifiOff,
                            title = stringResource(R.string.devices_not_on_wifi_title),
                            message = stringResource(R.string.devices_not_on_wifi_message),
                            modifier = Modifier.widthIn(max = CONTENT_MAX_WIDTH).fillMaxWidth().padding(top = 48.dp),
                        )

                        DeviceScanStatus.NEEDS_LOCAL_NETWORK_ACCESS -> AccessCard(
                            onAllow = onAllowLocalNetwork,
                            modifier = Modifier.widthIn(max = CONTENT_MAX_WIDTH).padding(16.dp),
                        )

                        DeviceScanStatus.SCANNING, DeviceScanStatus.DONE -> scan?.let {
                            DeviceList(it, onRescan, onOpenSignalTracker, onOpenRouter)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DeviceList(scan: DeviceScan, onRescan: () -> Unit, onOpenSignalTracker: () -> Unit, onOpenRouter: () -> Unit) {
    var expanded by rememberSaveable { mutableStateOf<String?>(null) }
    LazyColumn(
        modifier = Modifier.widthIn(max = CONTENT_MAX_WIDTH).fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "summary") { SummaryCard(scan, onRescan) }
        items(scan.devices, key = { it.address }) { device ->
            DeviceCard(
                device = device,
                expanded = expanded == device.address,
                onToggle = { expanded = device.address.takeUnless { it == expanded } },
                modifier = Modifier.animateItem(),
            )
        }
        item(key = "about") { AboutCard(onOpenSignalTracker, onOpenRouter) }
    }
}

@Composable
private fun SummaryCard(scan: DeviceScan, onRescan: () -> Unit) {
    val scanning = scan.status == DeviceScanStatus.SCANNING
    WifiDoctorCard(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.Bottom) {
            AnimatedCounter(
                value = scan.devices.size,
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = pluralStringResource(R.plurals.devices_found, scan.devices.size),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(bottom = 6.dp),
            )
        }
        scan.subnet?.let {
            Text(
                text = stringResource(R.string.devices_subnet, it.label()),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(12.dp))
        AnimatedContent(targetState = scanning, label = "scanProgress") { isScanning ->
            Column {
                if (isScanning) {
                    LinearProgressIndicator(progress = { scan.progress }, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.devices_progress, scan.probed, scan.total),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Text(
                        text = stringResource(R.string.devices_done, scan.total),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = onRescan) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.devices_rescan))
                    }
                }
            }
        }
    }
}

/** "192.168.1.0/24": the network part of the phone's address, with its prefix length. */
private fun LocalSubnet.label(): String {
    val address = ipv4ToInt(ownAddress) ?: return ownAddress
    val mask = if (prefixLength <= 0) 0 else -1 shl (Int.SIZE_BITS - prefixLength.coerceAtMost(Int.SIZE_BITS))
    return "${intToIpv4(address and mask)}/$prefixLength"
}

@Composable
private fun DeviceCard(device: NetworkDevice, expanded: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    WifiDoctorCard(modifier = modifier.fillMaxWidth(), onClick = onToggle, contentPadding = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier.size(44.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(device.type.icon, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
            }
            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                Text(device.title(), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    text = listOfNotNull(device.address, device.model ?: device.manufacturer).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                when {
                    device.isRouter -> Pill(text = stringResource(R.string.devices_router), color = MaterialTheme.colorScheme.tertiary)

                    device.isThisDevice -> Pill(
                        text = stringResource(R.string.devices_this_phone),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                device.latencyMillis?.let {
                    Text(
                        text = stringResource(R.string.devices_latency, it.roundToInt().coerceAtLeast(1)),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        AnimatedVisibility(visible = expanded) { DeviceDetails(device) }
    }
}

@Composable
private fun DeviceDetails(device: NetworkDevice) {
    Column(Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Detail(R.string.devices_detail_type, stringResource(device.type.labelRes))
        device.manufacturer?.let { Detail(R.string.devices_detail_maker, it) }
        device.model?.let { Detail(R.string.devices_detail_model, it) }
        device.hostname?.let { Detail(R.string.devices_detail_hostname, it, monospace = true) }
        if (device.sources.isNotEmpty()) {
            Detail(R.string.devices_detail_found_by, device.sources.map { stringResource(it.labelRes) }.joinToString(", "))
        }
        if (device.services.isNotEmpty()) {
            Detail(R.string.devices_detail_services, device.services.joinToString("\n") { it.serviceLabel() }, monospace = true)
        }
    }
}

/** `_googlecast._tcp` → `googlecast`, `urn:schemas-upnp-org:device:MediaRenderer:1` → `MediaRenderer`. */
private fun String.serviceLabel(): String = when {
    startsWith("urn:") -> split(':').getOrNull(URN_TYPE_INDEX) ?: this
    startsWith("_") -> removePrefix("_").substringBefore("._")
    else -> this
}

private const val URN_TYPE_INDEX = 3

@Composable
private fun Detail(label: Int, value: String, monospace: Boolean = false) {
    Row {
        Text(
            text = stringResource(label),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(96.dp),
        )
        Text(
            text = value,
            style = if (monospace) {
                MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace)
            } else {
                MaterialTheme.typography.bodyMedium
            },
        )
    }
}

@Composable
private fun AccessCard(onAllow: () -> Unit, modifier: Modifier = Modifier) {
    WifiDoctorCard(modifier = modifier.fillMaxWidth(), contentPadding = 16.dp) {
        Row {
            Icon(Icons.Rounded.Lan, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(12.dp))
            Column {
                Text(stringResource(R.string.devices_access_title), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text(
                    stringResource(R.string.devices_access_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                FilledTonalButton(onClick = onAllow) { Text(stringResource(R.string.devices_allow)) }
            }
        }
    }
}

@Composable
private fun AboutCard(onOpenSignalTracker: () -> Unit, onOpenRouter: () -> Unit) {
    WifiDoctorCard(contentPadding = 16.dp) {
        SectionHeader(title = stringResource(R.string.devices_about_title))
        Spacer(Modifier.height(8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                R.string.devices_about_mac,
                R.string.devices_about_missing,
                R.string.devices_about_private,
                R.string.devices_about_tracker,
                R.string.devices_about_router,
            )
                .forEach { Text(stringResource(it), style = MaterialTheme.typography.bodyMedium) }
        }
        Spacer(Modifier.height(12.dp))
        OutlinedButton(onClick = onOpenSignalTracker) {
            Icon(Icons.Rounded.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.devices_open_tracker))
        }
        OutlinedButton(onClick = onOpenRouter) {
            Icon(Icons.Rounded.Router, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.devices_open_router))
        }
    }
}

@Composable
private fun NetworkDevice.title(): String = displayName
    ?: when {
        isThisDevice -> stringResource(R.string.devices_this_phone)
        isRouter -> stringResource(R.string.devices_router)
        else -> manufacturer?.let { stringResource(R.string.devices_maker_device, it) } ?: stringResource(type.labelRes)
    }

private val DeviceType.icon: ImageVector
    get() = when (this) {
        DeviceType.ROUTER -> Icons.Rounded.Router
        DeviceType.PHONE -> Icons.Rounded.Smartphone
        DeviceType.TABLET -> Icons.Rounded.Tablet
        DeviceType.COMPUTER -> Icons.Rounded.Computer
        DeviceType.TV -> Icons.Rounded.Tv
        DeviceType.STREAMING -> Icons.Rounded.Cast
        DeviceType.SPEAKER -> Icons.Rounded.Speaker
        DeviceType.PRINTER -> Icons.Rounded.Print
        DeviceType.CAMERA -> Icons.Rounded.Videocam
        DeviceType.GAME_CONSOLE -> Icons.Rounded.SportsEsports
        DeviceType.SMART_HOME -> Icons.Rounded.Lightbulb
        DeviceType.STORAGE -> Icons.Rounded.Storage
        DeviceType.UNKNOWN -> Icons.Rounded.DevicesOther
    }

private val DeviceType.labelRes: Int
    get() = when (this) {
        DeviceType.ROUTER -> R.string.devices_type_router
        DeviceType.PHONE -> R.string.devices_type_phone
        DeviceType.TABLET -> R.string.devices_type_tablet
        DeviceType.COMPUTER -> R.string.devices_type_computer
        DeviceType.TV -> R.string.devices_type_tv
        DeviceType.STREAMING -> R.string.devices_type_streaming
        DeviceType.SPEAKER -> R.string.devices_type_speaker
        DeviceType.PRINTER -> R.string.devices_type_printer
        DeviceType.CAMERA -> R.string.devices_type_camera
        DeviceType.GAME_CONSOLE -> R.string.devices_type_game_console
        DeviceType.SMART_HOME -> R.string.devices_type_smart_home
        DeviceType.STORAGE -> R.string.devices_type_storage
        DeviceType.UNKNOWN -> R.string.devices_type_unknown
    }

private val DiscoverySource.labelRes: Int
    get() = when (this) {
        DiscoverySource.PING -> R.string.devices_source_ping
        DiscoverySource.MDNS -> R.string.devices_source_mdns
        DiscoverySource.SSDP -> R.string.devices_source_ssdp
        DiscoverySource.NETBIOS -> R.string.devices_source_netbios
        DiscoverySource.DNS -> R.string.devices_source_dns
    }
