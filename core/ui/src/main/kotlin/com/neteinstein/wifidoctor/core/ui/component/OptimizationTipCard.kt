package com.neteinstein.wifidoctor.core.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.Expand
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.SignalWifiBad
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.neteinstein.wifidoctor.core.designsystem.component.Pill
import com.neteinstein.wifidoctor.core.designsystem.component.WifiDoctorCard
import com.neteinstein.wifidoctor.core.model.ChannelChangeReason
import com.neteinstein.wifidoctor.core.model.OptimizationTip
import com.neteinstein.wifidoctor.core.model.WifiBand
import com.neteinstein.wifidoctor.core.model.WifiNetwork
import com.neteinstein.wifidoctor.core.model.WifiSecurity
import com.neteinstein.wifidoctor.core.ui.R
import com.neteinstein.wifidoctor.core.ui.color
import com.neteinstein.wifidoctor.core.ui.displayName
import com.neteinstein.wifidoctor.core.ui.labelRes

/** What a tip says, resolved from resources. */
data class TipText(val title: String, val body: String)

/**
 * One optimisation tip: what to change, why, and for moves the change itself ("Ch 6 → Ch 1"). With
 * [bandNetworks], a move is also previewed on a small spectrum chart with the suggested spot as a ghost.
 */
@Composable
fun OptimizationTipCard(
    tip: OptimizationTip,
    modifier: Modifier = Modifier,
    bandNetworks: List<WifiNetwork> = emptyList(),
    showNetworkName: Boolean = true,
) {
    val text = tipText(tip)
    val impactColor = tip.impact.color()
    WifiDoctorCard(modifier = modifier.fillMaxWidth(), contentPadding = 16.dp) {
        Row(verticalAlignment = Alignment.Top) {
            Surface(shape = CircleShape, color = impactColor.copy(alpha = 0.16f), modifier = Modifier.size(40.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(tip.icon, contentDescription = null, tint = impactColor, modifier = Modifier.size(22.dp))
                }
            }
            Column(modifier = Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(text = text.title, style = MaterialTheme.typography.titleSmall)
                if (showNetworkName) {
                    Text(
                        text = stringResource(
                            R.string.core_ui_tip_network,
                            tip.network.displayName(),
                            stringResource(tip.network.band.labelRes),
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Pill(text = stringResource(tip.impact.labelRes), color = impactColor)
        }
        Spacer(Modifier.height(10.dp))
        Text(text = text.body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (tip is OptimizationTip.Move) {
            Spacer(Modifier.height(12.dp))
            MoveSummary(tip)
            if (bandNetworks.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                SpectrumChart(
                    band = tip.network.band,
                    networks = bandNetworks,
                    highlightedBssid = tip.network.bssid,
                    overlays = SpectrumOverlays(
                        ownedBssids = setOf(tip.network.bssid),
                        suggestedMoves = listOf(tip),
                        visible = setOf(SpectrumLayer.SUGGESTED_MOVES, SpectrumLayer.CHANNEL_GUIDE),
                    ),
                    chartHeight = 170.dp,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/** "Ch 6 · 20 MHz (Busy) → Ch 1 · 20 MHz (Quiet)", coloured by congestion. */
@Composable
private fun MoveSummary(move: OptimizationTip.Move) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Pill(
            text = stringResource(
                R.string.core_ui_tip_placement,
                move.network.channel,
                move.network.channelWidth.totalWidthMhz,
                stringResource(move.currentCongestion.labelRes),
            ),
            color = move.currentCongestion.color(),
        )
        Icon(
            Icons.AutoMirrored.Rounded.ArrowForward,
            contentDescription = stringResource(R.string.core_ui_tip_becomes),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
        Pill(
            text = stringResource(
                R.string.core_ui_tip_placement,
                move.suggestedChannel,
                move.suggestedWidth.totalWidthMhz,
                stringResource(move.suggestedCongestion.labelRes),
            ),
            color = move.suggestedCongestion.color(),
        )
    }
}

private val OptimizationTip.icon: ImageVector
    get() = when (this) {
        is OptimizationTip.ChangeChannel -> Icons.Rounded.SwapHoriz
        is OptimizationTip.ChangeWidth -> if (isWider) Icons.Rounded.Expand else Icons.Rounded.Compress
        is OptimizationTip.ImproveSecurity -> Icons.Rounded.Lock
        is OptimizationTip.EnableBand -> Icons.Rounded.Speed
        is OptimizationTip.WeakSignal -> Icons.Rounded.SignalWifiBad
        is OptimizationTip.UpgradeRouter -> Icons.Rounded.Router
    }

/** Short pill marking one of the user's own networks. */
@Composable
fun OwnedPill(modifier: Modifier = Modifier) {
    Pill(
        text = stringResource(R.string.core_ui_owned),
        color = MaterialTheme.colorScheme.primary,
        icon = Icons.Rounded.Home,
        modifier = modifier,
    )
}

/** Title and explanation of a tip, in the user's language. */
@Composable
fun tipText(tip: OptimizationTip): TipText {
    val name = tip.network.displayName()
    return when (tip) {
        is OptimizationTip.ChangeChannel -> TipText(
            title = stringResource(R.string.core_ui_tip_channel_title, name, tip.suggestedChannel),
            body = when (tip.reason) {
                ChannelChangeReason.CONGESTION -> stringResource(
                    R.string.core_ui_tip_channel_congestion,
                    tip.network.channel,
                    tip.suggestedChannel,
                )

                ChannelChangeReason.OVERLAPPING_CHANNELS -> stringResource(R.string.core_ui_tip_channel_overlapping, tip.network.channel)

                ChannelChangeReason.OWN_INTERFERENCE -> stringResource(
                    R.string.core_ui_tip_channel_own,
                    tip.conflictingNetwork?.displayName().orEmpty(),
                    tip.suggestedChannel,
                )

                ChannelChangeReason.DFS -> stringResource(R.string.core_ui_tip_channel_dfs, tip.network.channel, tip.suggestedChannel)
            },
        )

        is OptimizationTip.ChangeWidth -> TipText(
            title = stringResource(
                if (tip.isWider) R.string.core_ui_tip_widen_title else R.string.core_ui_tip_narrow_title,
                name,
                tip.suggestedWidth.totalWidthMhz,
            ),
            body = when {
                tip.isWider -> stringResource(R.string.core_ui_tip_widen_body, tip.suggestedChannel, tip.suggestedWidth.totalWidthMhz)

                tip.network.band == WifiBand.GHZ_2_4 ->
                    stringResource(R.string.core_ui_tip_narrow_2_4_body, tip.network.channelWidth.totalWidthMhz, tip.suggestedChannel)

                else -> stringResource(
                    R.string.core_ui_tip_narrow_body,
                    tip.network.channelWidth.totalWidthMhz,
                    tip.suggestedWidth.totalWidthMhz,
                    tip.suggestedChannel,
                )
            },
        )

        is OptimizationTip.ImproveSecurity -> when (tip.network.security) {
            WifiSecurity.OPEN -> TipText(
                title = stringResource(R.string.core_ui_tip_security_open_title, name),
                body = stringResource(R.string.core_ui_tip_security_open_body),
            )

            WifiSecurity.WPA2 -> TipText(
                title = stringResource(R.string.core_ui_tip_security_wpa3_title, name),
                body = stringResource(R.string.core_ui_tip_security_wpa3_body),
            )

            else -> {
                val current = stringResource(tip.network.security.labelRes)
                TipText(
                    title = stringResource(R.string.core_ui_tip_security_weak_title, name, current),
                    body = stringResource(R.string.core_ui_tip_security_weak_body, current),
                )
            }
        }

        is OptimizationTip.EnableBand -> TipText(
            title = stringResource(R.string.core_ui_tip_band_title, stringResource(tip.band.labelRes), name),
            body = stringResource(R.string.core_ui_tip_band_body, stringResource(tip.band.labelRes)),
        )

        is OptimizationTip.WeakSignal -> TipText(
            title = stringResource(R.string.core_ui_tip_weak_title, name),
            body = stringResource(R.string.core_ui_tip_weak_body, tip.network.rssiDbm),
        )

        is OptimizationTip.UpgradeRouter -> TipText(
            title = stringResource(R.string.core_ui_tip_upgrade_title, name),
            body = stringResource(R.string.core_ui_tip_upgrade_body),
        )
    }
}
