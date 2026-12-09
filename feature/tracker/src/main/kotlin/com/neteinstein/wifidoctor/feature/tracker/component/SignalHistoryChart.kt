package com.neteinstein.wifidoctor.feature.tracker.component

import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.neteinstein.wifidoctor.core.designsystem.theme.WifiDoctorTheme
import com.neteinstein.wifidoctor.core.model.SignalReading
import com.neteinstein.wifidoctor.core.model.SignalStrength
import com.neteinstein.wifidoctor.core.ui.color

/** Few readings still spread over a sensible width instead of one giant step. */
private const val MIN_SLOTS = 20
private val GRID_DBM = listOf(-40, -60, -80)

/**
 * Signal over the last readings, newest on the right; higher is closer. The line takes the colour of
 * the signal level it passes through, and a dashed line marks [peakDbm].
 */
@Composable
internal fun SignalHistoryChart(readings: List<SignalReading>, peakDbm: Int?, modifier: Modifier = Modifier) {
    val levels = listOf(SignalStrength.EXCELLENT, SignalStrength.GOOD, SignalStrength.FAIR, SignalStrength.WEAK).map { it.color() }
    val gridColor = WifiDoctorTheme.extendedColors.chartGrid
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val peakColor = MaterialTheme.colorScheme.primary
    val textMeasurer = rememberTextMeasurer()
    Canvas(modifier) {
        fun y(dbm: Int) = size.height * (1f - SignalStrength.quality(dbm))

        GRID_DBM.forEach { dbm ->
            drawLine(gridColor, Offset(0f, y(dbm)), Offset(size.width, y(dbm)), strokeWidth = 1.dp.toPx())
            drawText(textMeasurer, dbm.toString(), Offset(0f, y(dbm) - 16.dp.toPx()), labelStyle)
        }
        peakDbm?.let { peak ->
            drawLine(
                color = peakColor,
                start = Offset(0f, y(peak)),
                end = Offset(size.width, y(peak)),
                strokeWidth = 1.5.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())),
            )
        }
        if (readings.isEmpty()) return@Canvas

        val slots = maxOf(readings.size, MIN_SLOTS)
        val step = size.width / (slots - 1)
        val firstSlot = slots - readings.size
        val points = readings.mapIndexed { index, reading -> Offset((firstSlot + index) * step, y(reading.rssiDbm)) }
        drawHistory(points, Brush.verticalGradient(levels, startY = y(-50), endY = y(-85)))
        drawCircle(levels.first(), radius = 6.dp.toPx(), center = points.last(), alpha = 0.25f)
        drawCircle(Brush.verticalGradient(levels, startY = y(-50), endY = y(-85)), radius = 3.5.dp.toPx(), center = points.last())
    }
}

private fun DrawScope.drawHistory(points: List<Offset>, brush: Brush) {
    if (points.size == 1) return
    val line = Path().apply {
        moveTo(points.first().x, points.first().y)
        points.drop(1).forEach { lineTo(it.x, it.y) }
    }
    val area = Path().apply {
        addPath(line)
        lineTo(points.last().x, size.height)
        lineTo(points.first().x, size.height)
        close()
    }
    drawPath(area, brush, alpha = 0.18f)
    drawPath(line, brush, style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
}
