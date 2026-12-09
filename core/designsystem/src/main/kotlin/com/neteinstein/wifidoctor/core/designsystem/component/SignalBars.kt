package com.neteinstein.wifidoctor.core.designsystem.component

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.neteinstein.wifidoctor.core.designsystem.theme.WifiDoctorMotion

private const val BAR_COUNT = 4

/**
 * Classic signal-strength bars. Bars fill with a springy animation when [bars] changes.
 *
 * @param bars number of lit bars, `0..4`.
 */
@Composable
fun SignalBars(
    bars: Int,
    color: Color,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
    trackColor: Color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f),
) {
    val animatedBars by animateFloatAsState(
        targetValue = bars.coerceIn(0, BAR_COUNT).toFloat(),
        animationSpec = WifiDoctorMotion.bouncy(),
        label = "signalBars",
    )
    Canvas(modifier = modifier.size(size)) {
        val gap = this.size.width * 0.1f
        val barWidth = (this.size.width - gap * (BAR_COUNT - 1)) / BAR_COUNT
        val radius = CornerRadius(barWidth / 3f)
        repeat(BAR_COUNT) { index ->
            val barHeight = this.size.height * (index + 1) / BAR_COUNT
            val x = index * (barWidth + gap)
            val topLeft = Offset(x, this.size.height - barHeight)
            drawRoundRect(color = trackColor, topLeft = topLeft, size = Size(barWidth, barHeight), cornerRadius = radius)
            val fill = (animatedBars - index).coerceIn(0f, 1f)
            if (fill > 0f) {
                val filledHeight = barHeight * fill
                drawRoundRect(
                    color = color,
                    topLeft = Offset(x, this.size.height - filledHeight),
                    size = Size(barWidth, filledHeight),
                    cornerRadius = radius,
                )
            }
        }
    }
}
