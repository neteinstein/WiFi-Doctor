package org.neteinstein.wifidoctor.feature.tracker.component

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import org.neteinstein.wifidoctor.core.model.Proximity

private const val RING_COUNT = 3
private const val CORE_FRACTION = 0.42f

/** Rings ripple out faster the nearer the access point is, like a "warmer, colder" game. */
private val Proximity?.pulseMillis: Int
    get() = when (this) {
        Proximity.RIGHT_HERE -> 600
        Proximity.VERY_CLOSE -> 900
        Proximity.CLOSE -> 1_300
        Proximity.SAME_AREA -> 1_800
        Proximity.FAR -> 2_400
        Proximity.VERY_FAR, null -> 3_200
    }

/**
 * A disc in the signal's [color] with rings rippling out of it, faster as [proximity] gets closer;
 * [content] (the reading) sits in the middle.
 */
@Composable
internal fun ProximityRadar(proximity: Proximity?, color: Color, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    // A new pace restarts the ripple; keyed by bucket so small signal changes do not stutter it.
    val phase by key(proximity) {
        rememberInfiniteTransition(label = "proximity").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(proximity.pulseMillis, easing = LinearEasing), RepeatMode.Restart),
            label = "ripple",
        )
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val outer = size.minDimension / 2f
            val core = outer * CORE_FRACTION
            drawCircle(Brush.radialGradient(listOf(color.copy(alpha = 0.20f), Color.Transparent), center, outer), outer)
            repeat(RING_COUNT) { index ->
                val ringPhase = (phase + index.toFloat() / RING_COUNT) % 1f
                drawCircle(
                    color = color.copy(alpha = (1f - ringPhase) * 0.55f),
                    radius = core + (outer - core) * ringPhase,
                    style = Stroke(width = 2.dp.toPx()),
                )
            }
            drawCircle(color.copy(alpha = 0.14f), core)
            drawCircle(color, core, style = Stroke(width = 3.dp.toPx()))
            drawCircle(color.copy(alpha = 0.35f), 4.dp.toPx(), Offset(center.x, center.y - core))
        }
        content()
    }
}
