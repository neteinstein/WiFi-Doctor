package org.neteinstein.wifidoctor.feature.dashboard.component

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.WifiFind
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.neteinstein.wifidoctor.core.designsystem.component.AnimatedCounter
import org.neteinstein.wifidoctor.core.designsystem.component.RadarSweep
import org.neteinstein.wifidoctor.core.designsystem.theme.WifiDoctorTheme
import org.neteinstein.wifidoctor.core.ui.rememberLastUpdatedLabel
import org.neteinstein.wifidoctor.feature.dashboard.R

/** Gradient hero with a live radar, the number of networks around and a scan button. */
@Composable
internal fun ScanHeroCard(
    totalNetworks: Int,
    isScanning: Boolean,
    isLoading: Boolean,
    lastUpdatedMillis: Long?,
    onScan: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val gradient = Brush.linearGradient(WifiDoctorTheme.extendedColors.heroGradient)
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = Color.Transparent,
        contentColor = Color.White,
    ) {
        Row(
            modifier = Modifier
                .background(gradient)
                .padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                RadarSweep(isScanning = isScanning || isLoading, color = Color.White, modifier = Modifier.size(104.dp))
                Icon(Icons.Rounded.WifiFind, contentDescription = null, modifier = Modifier.size(28.dp))
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                AnimatedCounter(value = totalNetworks, style = MaterialTheme.typography.displayMedium)
                Text(
                    text = pluralStringResource(R.plurals.dashboard_networks_nearby, totalNetworks),
                    style = MaterialTheme.typography.titleMedium,
                )
                val updatedLabel = rememberLastUpdatedLabel(lastUpdatedMillis)
                AnimatedContent(targetState = isScanning || isLoading, label = "scanStatus") { scanning ->
                    Text(
                        text = when {
                            scanning && isLoading -> stringResource(R.string.dashboard_waiting_for_results)
                            scanning -> stringResource(R.string.dashboard_scanning)
                            else -> updatedLabel.orEmpty()
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.8f),
                    )
                }
                FilledTonalButton(onClick = onScan, enabled = !isScanning, modifier = Modifier.padding(top = 8.dp)) {
                    Text(stringResource(R.string.dashboard_scan))
                }
            }
        }
    }
}
