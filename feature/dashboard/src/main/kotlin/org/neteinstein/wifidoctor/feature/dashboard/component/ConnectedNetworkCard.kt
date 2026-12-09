package org.neteinstein.wifidoctor.feature.dashboard.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.neteinstein.wifidoctor.core.designsystem.component.Pill
import org.neteinstein.wifidoctor.core.designsystem.component.SignalBars
import org.neteinstein.wifidoctor.core.designsystem.component.WifiDoctorCard
import org.neteinstein.wifidoctor.core.domain.usecase.ChannelAdvice
import org.neteinstein.wifidoctor.core.model.ConnectedNetwork
import org.neteinstein.wifidoctor.core.ui.R as CoreUiR
import org.neteinstein.wifidoctor.core.ui.color
import org.neteinstein.wifidoctor.core.ui.labelRes
import org.neteinstein.wifidoctor.core.ui.standardLabel
import org.neteinstein.wifidoctor.feature.dashboard.R

@Composable
internal fun ConnectedNetworkCard(network: ConnectedNetwork, advice: ChannelAdvice?, modifier: Modifier = Modifier) {
    WifiDoctorCard(modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.dashboard_connected_to),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = network.ssid ?: stringResource(R.string.dashboard_current_network),
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                SignalBars(bars = network.signalStrength.bars, color = network.signalStrength.color(), size = 28.dp)
                Text(
                    text = stringResource(CoreUiR.string.core_ui_dbm, network.rssiDbm),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            network.band?.let { band -> Pill(text = stringResource(band.labelRes), color = band.color()) }
            network.channel?.let {
                Pill(text = stringResource(CoreUiR.string.core_ui_channel, it), color = MaterialTheme.colorScheme.primary)
            }
            Pill(text = standardLabel(network.standard, network.band), color = MaterialTheme.colorScheme.tertiary)
            network.linkSpeedMbps?.let {
                Pill(text = stringResource(R.string.dashboard_link_speed, it), color = MaterialTheme.colorScheme.secondary)
            }
        }
        if (advice != null) {
            Spacer(Modifier.height(12.dp))
            ChannelAdviceRow(advice)
        }
    }
}

@Composable
private fun ChannelAdviceRow(advice: ChannelAdvice) {
    val suggested = advice.suggestedChannel
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(
            imageVector = if (suggested != null) Icons.Rounded.AutoAwesome else Icons.Rounded.CheckCircle,
            contentDescription = null,
            tint = if (suggested != null) MaterialTheme.colorScheme.tertiary else advice.currentCongestion.color(),
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = if (suggested != null) {
                stringResource(
                    R.string.dashboard_advice_switch,
                    advice.currentChannel,
                    stringResource(advice.currentCongestion.labelRes).lowercase(),
                    suggested,
                )
            } else {
                stringResource(R.string.dashboard_advice_good, advice.currentChannel)
            },
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}
