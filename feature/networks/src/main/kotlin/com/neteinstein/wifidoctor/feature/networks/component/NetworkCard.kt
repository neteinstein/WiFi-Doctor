package com.neteinstein.wifidoctor.feature.networks.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.neteinstein.wifidoctor.core.designsystem.component.Pill
import com.neteinstein.wifidoctor.core.designsystem.component.SignalBars
import com.neteinstein.wifidoctor.core.designsystem.component.WifiDoctorCard
import com.neteinstein.wifidoctor.core.designsystem.theme.tabularNumbers
import com.neteinstein.wifidoctor.core.model.WifiNetwork
import com.neteinstein.wifidoctor.core.ui.R as CoreUiR
import com.neteinstein.wifidoctor.core.ui.color
import com.neteinstein.wifidoctor.core.ui.component.OwnedPill
import com.neteinstein.wifidoctor.core.ui.displayName
import com.neteinstein.wifidoctor.core.ui.labelRes
import com.neteinstein.wifidoctor.core.ui.networkColor
import com.neteinstein.wifidoctor.core.ui.sharedBoundsIfAvailable
import com.neteinstein.wifidoctor.core.ui.standardLabel
import com.neteinstein.wifidoctor.feature.networks.R

@Composable
internal fun NetworkCard(network: WifiNetwork, onClick: () -> Unit, modifier: Modifier = Modifier, isOwned: Boolean = false) {
    val strength = network.signalStrength
    WifiDoctorCard(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().sharedBoundsIfAvailable("network-card-${network.bssid}"),
        contentPadding = 16.dp,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = CircleShape, color = networkColor(network.bssid).copy(alpha = 0.16f), modifier = Modifier.size(48.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    SignalBars(bars = strength.bars, color = strength.color(), size = 22.dp)
                }
            }
            Column(modifier = Modifier.weight(1f).padding(horizontal = 14.dp)) {
                Text(
                    text = network.displayName(),
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = if (network.isHidden) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = network.bssid,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = network.rssiDbm.toString(),
                    style = MaterialTheme.typography.titleLarge.tabularNumbers,
                    color = strength.color(),
                )
                Text(text = "dBm", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        FlowRow(
            modifier = Modifier.padding(top = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (isOwned) OwnedPill()
            Pill(text = stringResource(network.band.labelRes), color = network.band.color())
            Pill(text = stringResource(CoreUiR.string.core_ui_channel, network.channel), color = MaterialTheme.colorScheme.primary)
            Pill(
                text = stringResource(R.string.networks_width, network.channelWidth.totalWidthMhz),
                color = MaterialTheme.colorScheme.secondary,
            )
            Pill(
                text = stringResource(network.security.labelRes),
                color = if (network.security.isSecure) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error,
                icon = if (network.security.isSecure) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
            )
            Pill(text = standardLabel(network.standard, network.band), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
