package io.github.marshalljr.pulse.core.designsystem

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class ChartPoint(val dayIndex: Int, val value: Double, val outsideBand: Boolean)

/**
 * Mise en forme fournie par l'écran : le design system ne connaît ni les unités ni les dates.
 *
 * @property axisValue libellé d'une graduation ou de l'étiquette de valeur sur l'axe Y.
 * @property dateLabel date courte d'un indice de jour (0 = premier jour de la période), pour l'axe X.
 * @property dateTitle date complète, en tête de l'infobulle et de la carte quand le curseur est actif.
 * @property tooltip lignes affichées sous la date dans l'infobulle du curseur.
 */
data class ChartFormat(
    val axisValue: (Double) -> String,
    val dateLabel: (Int) -> String,
    val dateTitle: (Int) -> String = dateLabel,
    val tooltip: (ChartPoint) -> List<String> = { listOf(axisValue(it.value)) },
)

/**
 * Courbe lissée et interactive : graduations sur l'axe Y, dates sur l'axe X, bande de la plage habituelle.
 *
 * Toucher la courbe affiche un curseur en croix (comme sur un graphique boursier) avec la date et la valeur ;
 * glisser horizontalement le déplace de jour en jour. Toucher à nouveau le même point le masque.
 * Aucun point n'est inventé entre deux mesures.
 */
@Composable
fun TrendChart(
    points: List<ChartPoint>,
    totalDays: Int,
    color: Color,
    description: String,
    format: ChartFormat,
    modifier: Modifier = Modifier,
    bandLow: Double? = null,
    bandHigh: Double? = null,
    height: Dp = 170.dp,
    onSelectionChange: (ChartPoint?) -> Unit = {},
) {
    val colors: PulseColors = PulseTheme.colors
    if (points.isEmpty()) {
        Text(
            "Pas encore de données sur cette période.",
            style = MaterialTheme.typography.bodySmall,
            color = colors.textMuted,
            modifier = modifier.padding(vertical = 12.dp),
        )
        return
    }
    val values: List<Double> = points.map { it.value } + listOfNotNull(bandLow, bandHigh)
    val scale: ChartMath.Scale = remember(values) { ChartMath.niceScale(values.min(), values.max()) }
    val measurer: TextMeasurer = rememberTextMeasurer()
    val haptics: HapticFeedback = LocalHapticFeedback.current
    var selected: Int? by remember(points) { mutableStateOf(null) }
    // Abscisses des points, mises à jour au dessin et lues par les gestes (pas d'état observé : aucune recomposition).
    val geometry = remember { ChartGeometry() }

    val axisStyle = TextStyle(fontSize = 11.sp, color = colors.textMuted)
    val tagStyle = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
    val tooltipTitle = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = colors.text)
    val tooltipLine = TextStyle(fontSize = 12.sp, color = colors.textMuted)

    fun select(index: Int?) {
        if (index == selected) return
        if (index != null) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        selected = index
        onSelectionChange(index?.let { points[it] })
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .semantics { contentDescription = description }
            .pointerInput(points, totalDays) {
                detectTapGestures { offset ->
                    val index: Int? = ChartMath.nearestIndex(geometry.xs, offset.x)
                    select(if (index == selected) null else index)
                }
            }
            .pointerInput(points, totalDays) {
                detectHorizontalDragGestures(
                    onDragStart = { offset -> select(ChartMath.nearestIndex(geometry.xs, offset.x)) },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        select(ChartMath.nearestIndex(geometry.xs, change.position.x))
                    },
                )
            },
    ) {
        val tickLabels: List<TextLayoutResult> = scale.ticks.map { measurer.measure(format.axisValue(it), axisStyle) }
        val gutter: Float = (tickLabels.maxOf { it.size.width } + 10.dp.toPx())
        val dot: Float = 4.dp.toPx()
        val top: Float = 8.dp.toPx()
        val bottom: Float = size.height - 20.dp.toPx()
        val right: Float = size.width - gutter
        fun x(index: Int): Float = if (totalDays <= 1) right / 2 else dot + (right - 2 * dot) * index / (totalDays - 1)
        fun y(value: Double): Float = (bottom - (bottom - top) * (value - scale.min) / (scale.max - scale.min)).toFloat()
        val offsets: List<Offset> = points.map { Offset(x(it.dayIndex), y(it.value)) }
        geometry.xs = offsets.map { it.x }

        // Graduations de l'axe Y : lignes très discrètes et valeurs à droite.
        scale.ticks.forEachIndexed { index, tick ->
            val ty: Float = y(tick)
            drawLine(colors.line.copy(alpha = 0.7f), Offset(0f, ty), Offset(right, ty), strokeWidth = 1f)
            val label: TextLayoutResult = tickLabels[index]
            drawText(label, topLeft = Offset(right + 8.dp.toPx(), (ty - label.size.height / 2f).coerceIn(0f, size.height - label.size.height)))
        }

        if (bandLow != null && bandHigh != null) {
            val bandTop: Float = y(bandHigh)
            val bandBottom: Float = y(bandLow)
            drawRect(colors.textMuted.copy(alpha = 0.08f), topLeft = Offset(0f, bandTop), size = Size(right, bandBottom - bandTop))
            val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 10f))
            drawLine(colors.textMuted.copy(alpha = 0.35f), Offset(0f, bandTop), Offset(right, bandTop), strokeWidth = 2f, pathEffect = dash)
            drawLine(colors.textMuted.copy(alpha = 0.35f), Offset(0f, bandBottom), Offset(right, bandBottom), strokeWidth = 2f, pathEffect = dash)
        }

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
                lineTo(offsets.last().x, bottom)
                lineTo(offsets.first().x, bottom)
                close()
            }
            drawPath(fill, Brush.verticalGradient(listOf(color.copy(alpha = 0.26f), Color.Transparent), startY = top, endY = bottom))
            drawPath(line, color, style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        points.forEachIndexed { index, point ->
            val center: Offset = offsets[index]
            when {
                point.outsideBand -> {
                    drawCircle(colors.surface, radius = dot + 3f, center = center)
                    drawCircle(colors.watch, radius = dot, center = center)
                }
                index == points.lastIndex || points.size <= 14 -> {
                    drawCircle(colors.surface, radius = dot, center = center)
                    drawCircle(color, radius = dot - 2f, center = center)
                }
            }
        }

        drawDateAxis(measurer, format, totalDays, axisStyle, right, bottom, ::x)

        selected?.takeIf { it in points.indices }?.let { index ->
            drawCrosshair(
                point = points[index],
                at = offsets[index],
                color = color,
                colors = colors,
                measurer = measurer,
                format = format,
                styles = CrosshairStyles(tagStyle, tooltipTitle, tooltipLine),
                top = top,
                bottom = bottom,
                right = right,
            )
        }
    }
}

/** Abscisses des points du dernier dessin, partagées avec les gestes. */
private class ChartGeometry {
    var xs: List<Float> = emptyList()
}

private data class CrosshairStyles(val tag: TextStyle, val title: TextStyle, val line: TextStyle)

/** Dates du premier, du milieu et du dernier jour de la période, sous la courbe. */
private fun DrawScope.drawDateAxis(
    measurer: TextMeasurer,
    format: ChartFormat,
    totalDays: Int,
    style: TextStyle,
    right: Float,
    bottom: Float,
    x: (Int) -> Float,
) {
    val indices: List<Int> = if (totalDays <= 2) listOf(0, totalDays - 1).distinct() else listOf(0, (totalDays - 1) / 2, totalDays - 1)
    indices.forEachIndexed { position, index ->
        val label: TextLayoutResult = measurer.measure(format.dateLabel(index), style)
        val left: Float = when (position) {
            0 -> 0f
            indices.lastIndex -> right - label.size.width
            else -> x(index) - label.size.width / 2f
        }
        drawText(label, topLeft = Offset(left.coerceIn(0f, right - label.size.width), bottom + 4.dp.toPx()))
    }
}

/** Curseur en croix : lignes pointillées, point mis en évidence, étiquette sur l'axe Y et infobulle. */
private fun DrawScope.drawCrosshair(
    point: ChartPoint,
    at: Offset,
    color: Color,
    colors: PulseColors,
    measurer: TextMeasurer,
    format: ChartFormat,
    styles: CrosshairStyles,
    top: Float,
    bottom: Float,
    right: Float,
) {
    val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f))
    drawLine(colors.text.copy(alpha = 0.55f), Offset(at.x, top), Offset(at.x, bottom), strokeWidth = 2f, pathEffect = dash)
    drawLine(colors.text.copy(alpha = 0.55f), Offset(0f, at.y), Offset(right, at.y), strokeWidth = 2f, pathEffect = dash)
    drawCircle(color.copy(alpha = 0.25f), radius = 10.dp.toPx(), center = at)
    drawCircle(colors.surface, radius = 5.dp.toPx(), center = at)
    drawCircle(color, radius = 3.5.dp.toPx(), center = at)

    // Étiquette de valeur posée sur l'axe Y, comme le prix courant d'un graphique boursier.
    val tag: TextLayoutResult = measurer.measure(format.axisValue(point.value), styles.tag)
    val tagPadding: Float = 4.dp.toPx()
    val tagHeight: Float = tag.size.height + 2 * tagPadding
    val tagTop: Float = (at.y - tagHeight / 2).coerceIn(0f, size.height - tagHeight)
    drawRoundRect(
        color = color,
        topLeft = Offset(right + 2.dp.toPx(), tagTop),
        size = Size(size.width - right - 2.dp.toPx(), tagHeight),
        cornerRadius = CornerRadius(6.dp.toPx()),
    )
    drawText(tag, topLeft = Offset(right + 2.dp.toPx() + tagPadding, tagTop + tagPadding))

    // Infobulle : date puis lignes fournies par l'écran ; elle bascule de côté près du bord droit.
    val lines: List<TextLayoutResult> =
        listOf(measurer.measure(format.dateTitle(point.dayIndex), styles.title)) +
            format.tooltip(point).map { measurer.measure(it, styles.line) }
    val padding: Float = 8.dp.toPx()
    val gap: Float = 2.dp.toPx()
    val boxWidth: Float = lines.maxOf { it.size.width } + 2 * padding
    val boxHeight: Float = lines.sumOf { it.size.height }.toFloat() + gap * (lines.size - 1) + 2 * padding
    val margin: Float = 12.dp.toPx()
    val boxLeft: Float = if (at.x + margin + boxWidth <= right) at.x + margin else (at.x - margin - boxWidth).coerceAtLeast(0f)
    drawRoundRect(colors.surfaceHigh.copy(alpha = 0.96f), topLeft = Offset(boxLeft, top), size = Size(boxWidth, boxHeight), cornerRadius = CornerRadius(10.dp.toPx()))
    drawRoundRect(
        colors.line,
        topLeft = Offset(boxLeft, top),
        size = Size(boxWidth, boxHeight),
        cornerRadius = CornerRadius(10.dp.toPx()),
        style = Stroke(width = 1.dp.toPx()),
    )
    var lineTop: Float = top + padding
    lines.forEach { line ->
        drawText(line, topLeft = Offset(boxLeft + padding, lineTop))
        lineTop += line.size.height + gap
    }
}

/**
 * Carte de l'écran Tendances : titre, valeur, évolution et courbe interactive.
 * Pendant que le curseur est actif, l'en-tête affiche la valeur et la date du point touché.
 */
@Composable
fun TrendCard(
    icon: ImageVector,
    tint: Color,
    title: String,
    value: String?,
    unit: String,
    points: List<ChartPoint>,
    totalDays: Int,
    format: ChartFormat,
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
    var cursor: ChartPoint? by remember(points) { mutableStateOf(null) }
    val shownCursor: ChartPoint? = cursor
    PulseCard(modifier = modifier, onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.padding(end = 8.dp))
            Text(title, style = MaterialTheme.typography.titleSmall, color = colors.text, modifier = Modifier.weight(1f))
            when {
                shownCursor != null -> Text(format.dateTitle(shownCursor.dayIndex), style = MaterialTheme.typography.labelMedium, color = tint)
                deltaText != null -> DeltaLabel(deltaText, deltaDirection, deltaGoodWhenUp)
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            val shown: String? = shownCursor?.let { format.axisValue(it.value) } ?: value
            Text(shown ?: "—", style = MaterialTheme.typography.headlineMedium, color = if (shown != null) colors.text else colors.textMuted)
            if (shown != null && unit.isNotEmpty()) {
                Spacer(Modifier.width(4.dp))
                Text(unit, style = MaterialTheme.typography.bodyMedium, color = colors.textMuted, modifier = Modifier.padding(bottom = 4.dp))
            }
        }
        Spacer(Modifier.height(8.dp))
        TrendChart(
            points = points,
            totalDays = totalDays,
            color = tint,
            description = "Évolution de $title",
            format = format,
            bandLow = bandLow,
            bandHigh = bandHigh,
            onSelectionChange = { cursor = it },
        )
        if (caption != null) {
            Spacer(Modifier.height(6.dp))
            Text(caption, style = MaterialTheme.typography.bodySmall, color = colors.textMuted)
        }
    }
}

/** Courbe de l'écran de détail, plus haute. */
@Composable
fun BaselineBandChart(
    points: List<ChartPoint>,
    totalDays: Int,
    bandLow: Double?,
    bandHigh: Double?,
    description: String,
    format: ChartFormat,
    modifier: Modifier = Modifier,
    onSelectionChange: (ChartPoint?) -> Unit = {},
) {
    TrendChart(
        points = points,
        totalDays = totalDays,
        color = PulseTheme.colors.violet,
        description = description,
        format = format,
        modifier = modifier,
        bandLow = bandLow,
        bandHigh = bandHigh,
        height = 230.dp,
        onSelectionChange = onSelectionChange,
    )
}
