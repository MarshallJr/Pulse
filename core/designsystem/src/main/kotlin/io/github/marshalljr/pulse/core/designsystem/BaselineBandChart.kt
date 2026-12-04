package io.github.marshalljr.pulse.core.designsystem

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

data class ChartPoint(val dayIndex: Int, val value: Double, val outsideBand: Boolean)

/**
 * Courbe lissée avec remplissage en dégradé et, si connue, la bande de la plage habituelle.
 * Les points hors bande sont mis en évidence ; aucun point n'est inventé entre deux mesures.
 */
@Composable
fun TrendChart(
    points: List<ChartPoint>,
    totalDays: Int,
    color: Color,
    description: String,
    modifier: Modifier = Modifier,
    bandLow: Double? = null,
    bandHigh: Double? = null,
    height: Dp = 110.dp,
) {
    val colors: PulseColors = PulseTheme.colors
    val values: List<Double> = points.map { it.value } + listOfNotNull(bandLow, bandHigh)
    if (values.isEmpty()) {
        Text(
            "Pas encore de données sur cette période.",
            style = MaterialTheme.typography.bodySmall,
            color = colors.textMuted,
            modifier = modifier.padding(vertical = 12.dp),
        )
        return
    }
    val rawMin: Double = values.min()
    val rawMax: Double = values.max()
    val pad: Double = ((rawMax - rawMin) * 0.15).coerceAtLeast(1.0)
    val yMin: Double = rawMin - pad
    val yMax: Double = rawMax + pad

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .semantics { contentDescription = description },
    ) {
        val width: Float = size.width
        val h: Float = size.height
        val dot: Float = 4.dp.toPx()
        fun x(index: Int): Float = if (totalDays <= 1) width / 2 else dot + (width - 2 * dot) * index / (totalDays - 1)
        fun y(value: Double): Float = (h * (1 - (value - yMin) / (yMax - yMin))).toFloat()

        if (bandLow != null && bandHigh != null) {
            val top: Float = y(bandHigh)
            val bottom: Float = y(bandLow)
            drawRect(colors.textMuted.copy(alpha = 0.08f), topLeft = Offset(0f, top), size = Size(width, bottom - top))
            val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 10f))
            drawLine(colors.line, Offset(0f, top), Offset(width, top), strokeWidth = 2f, pathEffect = dash)
            drawLine(colors.line, Offset(0f, bottom), Offset(width, bottom), strokeWidth = 2f, pathEffect = dash)
        }

        val offsets: List<Offset> = points.map { Offset(x(it.dayIndex), y(it.value)) }
        if (offsets.size >= 2) {
            val line = Path().apply {
                moveTo(offsets.first().x, offsets.first().y)
                for (i in 1 until offsets.size) {
                    val previous: Offset = offsets[i - 1]
                    val current: Offset = offsets[i]
                    val midX: Float = (previous.x + current.x) / 2
                    cubicTo(midX, previous.y, midX, current.y, current.x, current.y)
                }
            }
            val fill = Path().apply {
                addPath(line)
                lineTo(offsets.last().x, h)
                lineTo(offsets.first().x, h)
                close()
            }
            drawPath(fill, Brush.verticalGradient(listOf(color.copy(alpha = 0.28f), Color.Transparent)))
            drawPath(line, color, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        points.forEachIndexed { index, point ->
            val center: Offset = offsets[index]
            val isLast: Boolean = index == points.lastIndex
            when {
                point.outsideBand -> {
                    drawCircle(colors.surface, radius = dot + 3f, center = center)
                    drawCircle(colors.watch, radius = dot, center = center)
                }
                isLast || points.size <= 14 -> {
                    drawCircle(colors.surface, radius = dot, center = center)
                    drawCircle(color, radius = dot - 2f, center = center)
                }
            }
        }
    }
}

/** Carte de l'écran Tendances : titre, dernière valeur, évolution et courbe. */
@Composable
fun TrendCard(
    icon: ImageVector,
    tint: Color,
    title: String,
    value: String?,
    unit: String,
    points: List<ChartPoint>,
    totalDays: Int,
    modifier: Modifier = Modifier,
    deltaText: String? = null,
    deltaDirection: Direction = Direction.FLAT,
    deltaGoodWhenUp: Boolean? = null,
    bandLow: Double? = null,
    bandHigh: Double? = null,
    caption: String? = null,
    onClick: (() -> Unit)? = null,
) {
    val colors: PulseColors = PulseTheme.colors
    PulseCard(modifier = modifier, onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.material3.Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.padding(end = 8.dp))
            Text(title, style = MaterialTheme.typography.titleSmall, color = colors.text, modifier = Modifier.weight(1f))
            if (deltaText != null) DeltaLabel(deltaText, deltaDirection, deltaGoodWhenUp)
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(value ?: "—", style = MaterialTheme.typography.headlineMedium, color = if (value != null) colors.text else colors.textMuted)
            if (value != null && unit.isNotEmpty()) {
                Spacer(Modifier.width(4.dp))
                Text(unit, style = MaterialTheme.typography.bodyMedium, color = colors.textMuted, modifier = Modifier.padding(bottom = 4.dp))
            }
        }
        Spacer(Modifier.height(8.dp))
        TrendChart(points, totalDays, tint, "Évolution de $title", bandLow = bandLow, bandHigh = bandHigh)
        if (caption != null) {
            Spacer(Modifier.height(6.dp))
            Text(caption, style = MaterialTheme.typography.bodySmall, color = colors.textMuted)
        }
    }
}

/** Courbe de l'écran de détail, avec libellés de dates sous l'axe. */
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
    Column(modifier = modifier) {
        TrendChart(points, totalDays, PulseTheme.colors.violet, description, bandLow = bandLow, bandHigh = bandHigh, height = 190.dp)
        Row(modifier = Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(firstLabel, style = MaterialTheme.typography.bodySmall, color = PulseTheme.colors.textMuted)
            Text(lastLabel, style = MaterialTheme.typography.bodySmall, color = PulseTheme.colors.textMuted)
        }
    }
}
