package org.neteinstein.wifidoctor.feature.survey.component

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import org.neteinstein.wifidoctor.core.designsystem.theme.WifiDoctorTheme
import org.neteinstein.wifidoctor.core.model.Heatmap
import org.neteinstein.wifidoctor.core.model.PlanPoint
import org.neteinstein.wifidoctor.core.model.SiteSurvey

/**
 * The floor plan (a picture, or a plain grid without one) with the heatmap on top, the measured spots,
 * the router and, while simulating, the spot being tried. Taps report where, in fractions of the plan.
 */
@Composable
internal fun FloorPlanCanvas(
    survey: SiteSurvey,
    heatmap: Heatmap?,
    floorPlan: ImageBitmap?,
    description: String,
    onTap: (PlanPoint) -> Unit,
    modifier: Modifier = Modifier,
    candidate: PlanPoint? = null,
) {
    val stops = signalColorStops()
    val heat = remember(heatmap, stops) { heatmap?.toBitmap(stops) }
    val gridColor = WifiDoctorTheme.extendedColors.chartGrid
    val paper = MaterialTheme.colorScheme.surfaceContainerHighest
    val router = rememberVectorPainter(Icons.Rounded.Router)
    val routerColor = MaterialTheme.colorScheme.primary
    val candidateColor = MaterialTheme.colorScheme.tertiary
    val onColor = MaterialTheme.colorScheme.surface
    val textMeasurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurface)
    Canvas(
        modifier
            .aspectRatio(survey.aspectRatio)
            .clipToBounds()
            .semantics { contentDescription = description }
            .pointerInput(onTap) {
                detectTapGestures { offset -> onTap(PlanPoint(offset.x / size.width, offset.y / size.height)) }
            },
    ) {
        drawRect(paper)
        if (floorPlan != null) {
            drawImage(floorPlan, dstSize = IntSize(size.width.toInt(), size.height.toInt()), filterQuality = FilterQuality.Medium)
        } else {
            drawGrid(gridColor)
        }
        // A few cells, smoothed by bilinear filtering into soft gradients; empty cells fade out.
        heat?.let {
            drawImage(
                it,
                srcSize = IntSize(it.width, it.height),
                dstOffset = IntOffset.Zero,
                dstSize = IntSize(size.width.toInt(), size.height.toInt()),
                alpha = HEAT_ALPHA,
                filterQuality = FilterQuality.Low,
            )
        }
        survey.points.forEach { point ->
            val center = point.position.toOffset(size)
            drawCircle(onColor, radius = 7.dp.toPx(), center = center)
            drawCircle(signalColor(point.rssiDbm, stops), radius = 5.dp.toPx(), center = center)
            // On a chip, so the label reads on any picture in either theme.
            val label = textMeasurer.measure("${point.rssiDbm}", labelStyle)
            val padding = 3.dp.toPx()
            val topLeft = center + Offset(-label.size.width / 2f, -label.size.height - 9.dp.toPx())
            drawRoundRect(
                onColor.copy(alpha = CHIP_ALPHA),
                topLeft = topLeft - Offset(padding, 0f),
                size = Size(label.size.width + 2 * padding, label.size.height.toFloat()),
                cornerRadius = CornerRadius(4.dp.toPx()),
            )
            drawText(label, topLeft = topLeft)
        }
        survey.router?.let { drawRouter(it.toOffset(size), router, routerColor, onColor) }
        candidate?.let { spot ->
            val center = spot.toOffset(size)
            drawCircle(
                candidateColor,
                radius = 18.dp.toPx(),
                center = center,
                style = Stroke(width = 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))),
            )
            drawRouter(center, router, candidateColor, onColor)
        }
    }
}

private const val HEAT_ALPHA = 0.6f
private const val CHIP_ALPHA = 0.8f
private const val GRID_LINES = 8

private fun PlanPoint.toOffset(size: Size) = Offset(x * size.width, y * size.height)

private fun DrawScope.drawGrid(color: Color) {
    val step = size.width / GRID_LINES
    var x = step
    while (x < size.width) {
        drawLine(color, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1.dp.toPx())
        x += step
    }
    var y = step
    while (y < size.height) {
        drawLine(color, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
        y += step
    }
}

private fun DrawScope.drawRouter(center: Offset, icon: Painter, color: Color, onColor: Color) {
    drawCircle(onColor, radius = 14.dp.toPx(), center = center)
    drawCircle(color, radius = 12.dp.toPx(), center = center)
    val iconSize = 16.dp.toPx()
    translate(center.x - iconSize / 2, center.y - iconSize / 2) {
        with(icon) { draw(Size(iconSize, iconSize), colorFilter = ColorFilter.tint(onColor)) }
    }
}

/** dBm → colour: green down to the call threshold, through amber at the browsing one, to red. */
internal data class SignalColorStops(val stops: List<Pair<Int, Color>>)

@Composable
@ReadOnlyComposable
internal fun signalColorStops(): SignalColorStops {
    val colors = WifiDoctorTheme.extendedColors
    return SignalColorStops(
        listOf(
            -55 to colors.congestionLow,
            -66 to colors.congestionLow,
            -69 to colors.congestionModerate,
            -76 to colors.congestionHigh,
            -85 to colors.congestionSevere,
        ),
    )
}

internal fun signalColor(rssiDbm: Int, colorStops: SignalColorStops): Color {
    val stops = colorStops.stops
    if (rssiDbm >= stops.first().first) return stops.first().second
    if (rssiDbm <= stops.last().first) return stops.last().second
    val upper = stops.indexOfFirst { it.first <= rssiDbm }
    val (highDbm, highColor) = stops[upper - 1]
    val (lowDbm, lowColor) = stops[upper]
    return lerp(highColor, lowColor, (highDbm - rssiDbm).toFloat() / (highDbm - lowDbm))
}

private fun Heatmap.toBitmap(stops: SignalColorStops): ImageBitmap {
    val pixels = IntArray(columns * rows) { index ->
        cells[index]?.let { signalColor(it, stops).toArgb() } ?: Color.Transparent.toArgb()
    }
    return Bitmap.createBitmap(pixels, columns, rows, Bitmap.Config.ARGB_8888).asImageBitmap()
}
