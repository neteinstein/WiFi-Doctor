package org.neteinstein.wifidoctor.feature.signal.component

import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import org.neteinstein.wifidoctor.core.designsystem.theme.WifiDoctorTheme
import org.neteinstein.wifidoctor.core.model.SignalSample
import org.neteinstein.wifidoctor.core.model.SignalStrength
import org.neteinstein.wifidoctor.core.model.WifiActivity
import org.neteinstein.wifidoctor.core.ui.color
import org.neteinstein.wifidoctor.feature.signal.R

private const val TOP_DBM = -30
private const val BOTTOM_DBM = -95
private const val MIN_SLOTS = 30
private val SNR_TICKS_DB = listOf(10, 25, 40, 55)

/**
 * Signal over the last readings, newest on the right, against the -67 dBm (calls and video) and
 * -70 dBm (browsing) lines. The right axis reads the same line as SNR, given [noiseFloorDbm].
 */
@Composable
internal fun SignalChart(samples: List<SignalSample>, noiseFloorDbm: Int, modifier: Modifier = Modifier) {
    val levels = listOf(SignalStrength.EXCELLENT, SignalStrength.GOOD, SignalStrength.FAIR, SignalStrength.WEAK).map { it.color() }
    val extended = WifiDoctorTheme.extendedColors
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val callsLabel = stringResource(R.string.signal_chart_calls_line)
    val browsingLabel = stringResource(R.string.signal_chart_browsing_line)
    val snrLabel = stringResource(R.string.signal_chart_snr_axis)
    val description = stringResource(R.string.signal_chart_description, samples.size)
    val textMeasurer = rememberTextMeasurer()
    Canvas(modifier.semantics { contentDescription = description }) {
        fun y(dbm: Int) = size.height * (TOP_DBM - dbm.coerceIn(BOTTOM_DBM, TOP_DBM)).toFloat() / (TOP_DBM - BOTTOM_DBM)

        // Good zone above the call line, a narrow amber band to the browsing line.
        val calls = y(WifiActivity.CALLS_AND_VIDEO.minimumRssiDbm)
        val browsing = y(WifiActivity.BROWSING.minimumRssiDbm)
        drawRect(extended.congestionLow.copy(alpha = 0.07f), size = Size(size.width, calls))
        drawRect(extended.congestionModerate.copy(alpha = 0.10f), topLeft = Offset(0f, calls), size = Size(size.width, browsing - calls))
        drawRect(
            extended.congestionSevere.copy(alpha = 0.06f),
            topLeft = Offset(0f, browsing),
            size = Size(
                size.width,
                size.height - browsing,
            ),
        )
        val dash = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))
        drawLine(extended.congestionLow, Offset(0f, calls), Offset(size.width, calls), strokeWidth = 1.dp.toPx(), pathEffect = dash)
        drawLine(
            extended.congestionModerate,
            Offset(0f, browsing),
            Offset(size.width, browsing),
            strokeWidth = 1.dp.toPx(),
            pathEffect = dash,
        )
        drawText(textMeasurer, callsLabel, Offset(4.dp.toPx(), calls - 16.dp.toPx()), labelStyle)
        drawText(textMeasurer, browsingLabel, Offset(4.dp.toPx(), browsing + 2.dp.toPx()), labelStyle)

        // Right axis: SNR is the same line, offset by the noise floor. Ticks under the axis title are left out.
        val axis = textMeasurer.measure(snrLabel, labelStyle)
        drawText(axis, topLeft = Offset(size.width - axis.size.width - 2.dp.toPx(), 0f))
        SNR_TICKS_DB.forEach { snr ->
            val dbm = noiseFloorDbm + snr
            val layout = textMeasurer.measure("$snr", labelStyle)
            val top = y(dbm) - layout.size.height / 2f
            if (dbm in BOTTOM_DBM..TOP_DBM && top > axis.size.height) {
                drawText(layout, topLeft = Offset(size.width - layout.size.width - 2.dp.toPx(), top))
            }
        }
        if (samples.isEmpty()) return@Canvas

        val slots = maxOf(samples.size, MIN_SLOTS)
        val step = (size.width - axis.size.width - 8.dp.toPx()) / (slots - 1)
        val firstSlot = slots - samples.size
        val points = samples.mapIndexed { index, sample -> Offset((firstSlot + index) * step, y(sample.rssiDbm)) }
        val brush = Brush.verticalGradient(levels, startY = y(-50), endY = y(-85))
        if (points.size > 1) {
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
            drawPath(area, brush, alpha = 0.16f)
            drawPath(line, brush, style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        drawCircle(levels.first(), radius = 7.dp.toPx(), center = points.last(), alpha = 0.25f)
        drawCircle(brush, radius = 4.dp.toPx(), center = points.last())
    }
}
