package com.neteinstein.wifidoctor.feature.tracker

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothDisabled
import androidx.compose.material.icons.automirrored.rounded.BluetoothSearching
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiFind
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.neteinstein.wifidoctor.core.designsystem.component.EmptyState
import com.neteinstein.wifidoctor.core.designsystem.component.Pill
import com.neteinstein.wifidoctor.core.designsystem.component.SignalBars
import com.neteinstein.wifidoctor.core.designsystem.component.WifiDoctorCard
import com.neteinstein.wifidoctor.core.model.BluetoothStatus
import com.neteinstein.wifidoctor.core.model.NearbyBluetoothDevice
import com.neteinstein.wifidoctor.core.model.SignalStrength
import com.neteinstein.wifidoctor.core.model.WifiNetwork
import com.neteinstein.wifidoctor.core.ui.color
import com.neteinstein.wifidoctor.core.ui.displayName
import com.neteinstein.wifidoctor.core.ui.labelRes

/** Bluetooth readings sit about this much below Wi-Fi ones for the same distance (see Proximity.ofBluetooth). */
private const val BLUETOOTH_BARS_OFFSET_DB = 18

@Composable
internal fun PickerContent(state: SignalTrackerUiState.Picking, actions: SignalTrackerActions) {
    LazyColumn(
        modifier = Modifier.widthIn(max = CONTENT_MAX_WIDTH).fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "tabs") { TabRow(state.tab, actions.onSelectTab) }
        when (state.tab) {
            TrackerTab.WIFI -> wifiItems(state, actions.onSelectAccessPoint)
            TrackerTab.BLUETOOTH -> bluetoothItems(state, actions)
        }
    }
}

@Composable
private fun TabRow(selected: TrackerTab, onSelect: (TrackerTab) -> Unit) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        TrackerTab.entries.forEachIndexed { index, tab ->
            SegmentedButton(
                selected = tab == selected,
                onClick = { onSelect(tab) },
                shape = SegmentedButtonDefaults.itemShape(index, TrackerTab.entries.size),
                icon = {
                    SegmentedButtonDefaults.Icon(active = tab == selected) {
                        Icon(
                            if (tab == TrackerTab.WIFI) Icons.Rounded.Wifi else Icons.Rounded.Bluetooth,
                            contentDescription = null,
                            modifier = Modifier.size(SegmentedButtonDefaults.IconSize),
                        )
                    }
                },
            ) {
                Text(stringResource(if (tab == TrackerTab.WIFI) R.string.tracker_tab_wifi else R.string.tracker_tab_bluetooth))
            }
        }
    }
}

private fun LazyListScope.intro(title: Int, body: Int) {
    item(key = "intro-$title") {
        Column(Modifier.padding(bottom = 4.dp)) {
            Text(stringResource(title), style = MaterialTheme.typography.titleLarge)
            Text(
                text = stringResource(body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun LazyListScope.wifiItems(state: SignalTrackerUiState.Picking, onSelect: (String) -> Unit) {
    intro(R.string.tracker_pick_title, R.string.tracker_pick_body)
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

private fun LazyListScope.bluetoothItems(state: SignalTrackerUiState.Picking, actions: SignalTrackerActions) {
    intro(R.string.tracker_pick_bt_title, R.string.tracker_pick_bt_body)
    when (state.bluetoothStatus) {
        BluetoothStatus.UNSUPPORTED -> item(key = "bt-unsupported") {
            EmptyState(
                icon = Icons.Rounded.BluetoothDisabled,
                title = stringResource(R.string.tracker_bt_unsupported_title),
                message = stringResource(R.string.tracker_bt_unsupported_message),
                modifier = Modifier.fillMaxWidth(),
            )
        }

        BluetoothStatus.NEEDS_PERMISSION -> item(key = "bt-permission") {
            ActionCard(
                icon = Icons.Rounded.Bluetooth,
                title = stringResource(R.string.tracker_bt_permission_title),
                body = stringResource(R.string.tracker_bt_permission_body),
                action = stringResource(R.string.tracker_allow),
                onAction = actions.onAllowBluetooth,
            )
        }

        BluetoothStatus.OFF -> item(key = "bt-off") {
            ActionCard(
                icon = Icons.Rounded.BluetoothDisabled,
                title = stringResource(R.string.tracker_bt_off_title),
                body = stringResource(R.string.tracker_bt_off_body),
                action = stringResource(R.string.tracker_bt_open_settings),
                onAction = actions.onOpenBluetoothSettings,
            )
        }

        BluetoothStatus.READY -> {
            if (state.bluetoothDevices.isEmpty()) {
                item(key = "bt-listening") {
                    EmptyState(
                        icon = Icons.AutoMirrored.Rounded.BluetoothSearching,
                        title = stringResource(R.string.tracker_bt_listening_title),
                        message = stringResource(R.string.tracker_bt_listening_message),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            items(state.bluetoothDevices, key = { it.address }) { device ->
                BluetoothRow(device, onClick = { actions.onSelectBluetoothDevice(device.address) }, modifier = Modifier.animateItem())
            }
            item(key = "bt-note") { Note(stringResource(R.string.tracker_bt_address_note)) }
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
private fun BluetoothRow(device: NearbyBluetoothDevice, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val strength = SignalStrength.fromRssi(device.rssiDbm + BLUETOOTH_BARS_OFFSET_DB)
    WifiDoctorCard(modifier = modifier.fillMaxWidth(), onClick = onClick, contentPadding = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SignalBars(bars = strength.bars, color = strength.color(), size = 24.dp)
            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                Text(device.title(), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    text = device.address,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = stringResource(R.string.tracker_dbm_value, device.rssiDbm),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Its own name when it sends one, else its maker's, else a placeholder. */
@Composable
internal fun NearbyBluetoothDevice.title(): String = name
    ?: manufacturer?.let { stringResource(R.string.tracker_bt_maker_device, it) }
    ?: stringResource(R.string.tracker_bt_unnamed)

@Composable
internal fun ActionCard(
    icon: ImageVector,
    title: String,
    body: String,
    action: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    WifiDoctorCard(modifier = modifier.fillMaxWidth(), contentPadding = 16.dp) {
        Row {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(12.dp))
            Column {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(12.dp))
                FilledTonalButton(onClick = onAction) { Text(action) }
            }
        }
    }
}

@Composable
internal fun Note(text: String, modifier: Modifier = Modifier) {
    Row(modifier.padding(horizontal = 4.dp, vertical = 4.dp)) {
        Icon(
            Icons.Rounded.Info,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(10.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
