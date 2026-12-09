package org.neteinstein.wifidoctor.core.designsystem.component

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

private const val DRIFT_MILLIS = 14_000

/**
 * Screen background with two slowly drifting, blurred colour blobs ("aurora").
 * Drawn behind content only, so it costs a couple of gradient fills per frame.
 */
@Composable
fun AuroraBackground(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val primary = MaterialTheme.colorScheme.primary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val drift by rememberInfiniteTransition(label = "aurora").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(DRIFT_MILLIS, easing = LinearEasing), RepeatMode.Reverse),
        label = "auroraDrift",
    )
    Box(
        modifier = modifier
            .background(MaterialTheme.colorScheme.background)
            .drawBehind {
                val radius = size.maxDimension * 0.55f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(primary.copy(alpha = 0.16f), Color.Transparent),
                        center = Offset(size.width * (0.1f + 0.25f * drift), size.height * 0.05f),
                        radius = radius,
                    ),
                    radius = radius,
                    center = Offset(size.width * (0.1f + 0.25f * drift), size.height * 0.05f),
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(tertiary.copy(alpha = 0.12f), Color.Transparent),
                        center = Offset(size.width * (0.95f - 0.2f * drift), size.height * 0.3f),
                        radius = radius * 0.8f,
                    ),
                    radius = radius * 0.8f,
                    center = Offset(size.width * (0.95f - 0.2f * drift), size.height * 0.3f),
                )
            },
        content = content,
    )
}
