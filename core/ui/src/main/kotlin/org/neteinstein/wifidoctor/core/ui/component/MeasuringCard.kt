package org.neteinstein.wifidoctor.core.ui.component

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.neteinstein.wifidoctor.core.designsystem.component.WifiDoctorCard
import org.neteinstein.wifidoctor.core.designsystem.theme.WifiDoctorMotion
import org.neteinstein.wifidoctor.core.model.ScanStability
import org.neteinstein.wifidoctor.core.ui.R

/** "Still measuring: scan 2 of 3", for places too small for [MeasuringCard]. Only meaningful until settled. */
@Composable
fun ScanStability.measuringLabel(): String = stringResource(R.string.core_ui_measuring_short, scanCount, ScanStability.SETTLED_SCANS)

/**
 * Tells the user that the advice below rests on too few scans to be firm yet, how far along it is, and
 * that walking around starts it over. Show it only while [stability] has not settled.
 */
@Composable
fun MeasuringCard(stability: ScanStability, modifier: Modifier = Modifier) {
    val accent = MaterialTheme.colorScheme.tertiary
    val progress by animateFloatAsState(
        targetValue = (stability.scanCount / ScanStability.SETTLED_SCANS.toFloat()).coerceIn(0f, 1f),
        animationSpec = WifiDoctorMotion.gentle(),
        label = "measuringProgress",
    )
    WifiDoctorCard(modifier = modifier.fillMaxWidth(), contentPadding = 16.dp) {
        Row(verticalAlignment = Alignment.Top) {
            Surface(shape = CircleShape, color = accent.copy(alpha = 0.16f), modifier = Modifier.size(40.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (stability.hasMoved) Icons.AutoMirrored.Rounded.DirectionsWalk else Icons.Rounded.HourglassTop,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
            Column(modifier = Modifier.weight(1f).padding(start = 12.dp)) {
                Text(
                    text = stringResource(
                        if (stability.hasMoved) R.string.core_ui_measuring_moved_title else R.string.core_ui_measuring_title,
                    ),
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    text = stringResource(R.string.core_ui_measuring_progress, stability.scanCount, ScanStability.SETTLED_SCANS),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = stringResource(R.string.core_ui_measuring_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(12.dp))
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier.fillMaxWidth(),
            color = accent,
            trackColor = accent.copy(alpha = 0.16f),
            drawStopIndicator = {},
        )
    }
}
