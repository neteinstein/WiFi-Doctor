package org.neteinstein.wifidoctor.core.designsystem.component

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp

private const val RING_COUNT = 3
private const val FULL_TURN = 360f
private const val SWEEP_MILLIS = 2_400
private const val PULSE_MILLIS = 1_800

/**
 * Animated radar: concentric rings, a rotating sweep and expanding pulses while [isScanning].
 * When idle the sweep keeps turning slowly so the screen still feels alive.
 */
@Composable
fun RadarSweep(isScanning: Boolean, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.primary) {
    val transition = rememberInfiniteTransition(label = "radar")
    val speed by animateFloatAsState(if (isScanning) 1f else 0.35f, tween(600), label = "radarSpeed")
    val angle by transition.animateFloat(
        initialValue = 0f,
        targetValue = FULL_TURN,
        animationSpec = infiniteRepeatable(tween(SWEEP_MILLIS, easing = LinearEasing)),
        label = "radarAngle",
    )
    val pulse by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(PULSE_MILLIS, easing = FastOutSlowInEasing), RepeatMode.Restart),
        label = "radarPulse",
    )
    val pulseAlpha by animateFloatAsState(if (isScanning) 1f else 0f, tween(400), label = "pulseAlpha")

    Canvas(modifier = modifier) {
        val radius = size.minDimension / 2
        val ringStroke = Stroke(width = 1.dp.toPx())
        repeat(RING_COUNT) { index ->
            drawCircle(color = color.copy(alpha = 0.18f), radius = radius * (index + 1) / RING_COUNT, style = ringStroke)
        }
        if (pulseAlpha > 0f) {
            drawCircle(
                color = color.copy(alpha = (1f - pulse) * 0.45f * pulseAlpha),
                radius = radius * pulse,
                style = Stroke(width = 2.dp.toPx()),
            )
        }
        rotate(degrees = angle * speed + angle * (1f - speed) * 0.35f) {
            drawCircle(
                brush = Brush.sweepGradient(
                    0f to Color.Transparent,
                    0.75f to Color.Transparent,
                    1f to color.copy(alpha = 0.55f),
                ),
                radius = radius,
            )
        }
        drawCircle(color = color, radius = 3.dp.toPx())
    }
}
