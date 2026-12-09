package org.neteinstein.wifidoctor.feature.dashboard.component

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.neteinstein.wifidoctor.core.designsystem.component.Pill
import org.neteinstein.wifidoctor.core.designsystem.component.SectionHeader
import org.neteinstein.wifidoctor.core.designsystem.component.WifiDoctorCard
import org.neteinstein.wifidoctor.core.designsystem.theme.WifiDoctorMotion
import org.neteinstein.wifidoctor.core.designsystem.theme.tabularNumbers
import org.neteinstein.wifidoctor.core.model.BandOccupancy
import org.neteinstein.wifidoctor.core.model.ChannelOccupancy
import org.neteinstein.wifidoctor.core.ui.color
import org.neteinstein.wifidoctor.core.ui.congestionColor
import org.neteinstein.wifidoctor.core.ui.labelRes
import org.neteinstein.wifidoctor.feature.dashboard.R

private val BAR_MAX_HEIGHT = 110.dp
private val BAR_MIN_HEIGHT = 6.dp

@Composable
internal fun ChannelCongestionCard(occupancy: BandOccupancy, modifier: Modifier = Modifier) {
    WifiDoctorCard(modifier = modifier) {
        SectionHeader(
            title = stringResource(R.string.dashboard_channels_title),
            subtitle = stringResource(R.string.dashboard_channels_subtitle),
        )
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            occupancy.recommendedChannel?.let {
                Pill(
                    text = stringResource(R.string.dashboard_best_channel, it),
                    color = MaterialTheme.colorScheme.primary,
                    icon = Icons.Rounded.Star,
                )
            }
            occupancy.busiestChannel?.let {
                Pill(text = stringResource(R.string.dashboard_busiest_channel, it), color = occupancy.congestion.color())
            }
        }
        Spacer(Modifier.height(16.dp))
        val listState = rememberLazyListState()
        // Bring the recommended channel into view on wide bands.
        LaunchedEffect(occupancy.band, occupancy.recommendedChannel) {
            val index = occupancy.channels.indexOfFirst { it.channel == occupancy.recommendedChannel }
            if (index > 2) listState.animateScrollToItem(index - 2)
        }
        LazyRow(state = listState, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            itemsIndexed(occupancy.channels, key = { _, channel -> "${occupancy.band}-${channel.channel}" }) { _, channel ->
                ChannelBar(channel = channel, isRecommended = channel.channel == occupancy.recommendedChannel)
            }
        }
    }
}

@Composable
private fun ChannelBar(channel: ChannelOccupancy, isRecommended: Boolean) {
    val barHeight by animateDpAsState(
        targetValue = BAR_MIN_HEIGHT + (BAR_MAX_HEIGHT - BAR_MIN_HEIGHT) * channel.congestion,
        animationSpec = WifiDoctorMotion.bouncy(),
        label = "channelBar",
    )
    val color = congestionColor(channel.congestion, hasNetworks = channel.networkCount > 0)
    val description = pluralStringResource(
        R.plurals.dashboard_channel_bar_description,
        channel.networkCount,
        channel.channel,
        channel.networkCount,
        stringResource(channel.level.labelRes),
    )
    Column(
        modifier = Modifier.width(30.dp).semantics(mergeDescendants = true) { contentDescription = description },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.height(18.dp), contentAlignment = Alignment.Center) {
            if (isRecommended) {
                Icon(
                    Icons.Rounded.Star,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp),
                )
            } else if (channel.networkCount > 0) {
                Text(
                    text = channel.networkCount.toString(),
                    style = MaterialTheme.typography.labelSmall.tabularNumbers,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Box(modifier = Modifier.height(BAR_MAX_HEIGHT), contentAlignment = Alignment.BottomCenter) {
            val shape = RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 3.dp, bottomEnd = 3.dp)
            Box(
                modifier = Modifier
                    .width(22.dp)
                    .height(barHeight)
                    .background(Brush.verticalGradient(listOf(color, color.copy(alpha = 0.55f))), shape)
                    .then(if (isRecommended) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, shape) else Modifier),
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = channel.channel.toString(),
            style = MaterialTheme.typography.labelSmall.tabularNumbers,
            color = if (isRecommended) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
