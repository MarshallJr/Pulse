package io.github.marshalljr.pulse.core.designsystem

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Arrangement

data class ChartPoint(val dayIndex: Int, val value: Double, val outsideBand: Boolean)

/**
 * Courbe quotidienne avec la bande de la plage habituelle (médiane ± 1,5 dispersion).
 * Les points hors bande sont mis en évidence.
 */
@Composable
fun BaselineBandChart(
    points: List<ChartPoint>,
    totalDays: Int,
    bandLow: Double?,
    bandHigh: Double?,
    firstLabel: String,
    lastLabel: String,
    description: String,
    modifier: Modifier = Modifier,
) {
    val colors: PulseColors = PulseTheme.colors
    val values: List<Double> = points.map { it.value } + listOfNotNull(bandLow, bandHigh)
    if (values.isEmpty()) {
        Text("Pas encore de données sur cette période.", style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
        return
    }
    val rawMin: Double = values.min()
    val rawMax: Double = values.max()
    val padding: Double = ((rawMax - rawMin) * 0.12).coerceAtLeast(1.0)
    val yMin: Double = rawMin - padding
    val yMax: Double = rawMax + padding

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(190.dp)
            .semantics { contentDescription = description },
    ) {
        val width: Float = size.width
        val height: Float = size.height
        fun x(index: Int): Float = if (totalDays <= 1) width / 2 else width * index / (totalDays - 1)
        fun y(value: Double): Float = (height * (1 - (value - yMin) / (yMax - yMin))).toFloat()

        if (bandLow != null && bandHigh != null) {
            val top: Float = y(bandHigh)
            val bottom: Float = y(bandLow)
            drawRect(colors.good.copy(alpha = 0.13f), topLeft = Offset(0f, top), size = Size(width, bottom - top))
            val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 10f))
            drawLine(colors.line, Offset(0f, top), Offset(width, top), strokeWidth = 2f, pathEffect = dash)
            drawLine(colors.line, Offset(0f, bottom), Offset(width, bottom), strokeWidth = 2f, pathEffect = dash)
        }
        if (points.size >= 2) {
            val path = Path()
            points.forEachIndexed { i, point ->
                if (i == 0) path.moveTo(x(point.dayIndex), y(point.value)) else path.lineTo(x(point.dayIndex), y(point.value))
            }
            drawPath(path, colors.good, style = Stroke(width = 5f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        points.forEach { point ->
            val center = Offset(x(point.dayIndex), y(point.value))
            if (point.outsideBand) {
                drawCircle(colors.surface, radius = 11f, center = center)
                drawCircle(colors.watch, radius = 8f, center = center)
            } else if (points.size < 2) {
                drawCircle(colors.good, radius = 7f, center = center)
            }
        }
    }
    Row(modifier = Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(firstLabel, style = MaterialTheme.typography.bodySmall, color = colors.textMuted)
        Text(lastLabel, style = MaterialTheme.typography.bodySmall, color = colors.textMuted)
    }
}
