package io.github.marshalljr.pulse.core.designsystem

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.HourglassEmpty
import androidx.compose.material.icons.outlined.RemoveCircleOutline
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Tonalité visuelle d'un statut ; les écrans font la correspondance avec les statuts métier. */
enum class StatusTone { GOOD, WATCH, ALERT, NEUTRAL, PENDING }

private data class ToneStyle(val content: Color, val container: Color, val icon: ImageVector)

@Composable
private fun toneStyle(tone: StatusTone): ToneStyle {
    val colors: PulseColors = PulseTheme.colors
    return when (tone) {
        StatusTone.GOOD -> ToneStyle(colors.good, colors.goodContainer, Icons.Outlined.CheckCircle)
        StatusTone.WATCH -> ToneStyle(colors.watch, colors.watchContainer, Icons.Outlined.Visibility)
        StatusTone.ALERT -> ToneStyle(colors.alert, colors.alertContainer, Icons.Outlined.ErrorOutline)
        StatusTone.NEUTRAL -> ToneStyle(colors.textMuted, colors.neutralContainer, Icons.Outlined.RemoveCircleOutline)
        StatusTone.PENDING -> ToneStyle(colors.textMuted, colors.neutralContainer, Icons.Outlined.HourglassEmpty)
    }
}

/** Puce de statut : icône + libellé, jamais la couleur seule. */
@Composable
fun StatusChip(label: String, tone: StatusTone, modifier: Modifier = Modifier) {
    val style: ToneStyle = toneStyle(tone)
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(style.container)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(style.icon, contentDescription = null, tint = style.content, modifier = Modifier.size(14.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = style.content, maxLines = 1)
    }
}

@Composable
fun PulseCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    container: Color = PulseTheme.colors.surface,
    border: Color = PulseTheme.colors.line,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clip(MaterialTheme.shapes.medium).clickable(onClick = onClick) else Modifier),
        shape = MaterialTheme.shapes.medium,
        color = container,
        border = BorderStroke(1.dp, border),
    ) {
        Column(modifier = Modifier.padding(16.dp), content = content)
    }
}

@Composable
fun Eyebrow(text: String, modifier: Modifier = Modifier, color: Color = PulseTheme.colors.textMuted) {
    Text(text.uppercase(), modifier = modifier, style = MaterialTheme.typography.labelSmall, color = color)
}

@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier, action: String? = null, onAction: (() -> Unit)? = null) {
    Row(
        modifier = modifier.fillMaxWidth().padding(top = 20.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        if (action != null && onAction != null) {
            Text(
                action,
                style = MaterialTheme.typography.labelMedium,
                color = PulseTheme.colors.good,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onAction)
                    .padding(horizontal = 8.dp, vertical = 12.dp),
            )
        }
    }
}

/** Anneau du score de récupération. [score] null : anneau vide (calibration ou données absentes). */
@Composable
fun ScoreRing(score: Int?, modifier: Modifier = Modifier, size: Dp = 112.dp, caption: String = "/ 100") {
    val colors: PulseColors = PulseTheme.colors
    Box(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = if (score != null) "Score de récupération $score sur 100" else "Score indisponible" },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val stroke = 9.dp.toPx()
            val diameter = this.size.minDimension - stroke
            val topLeft = Offset(stroke / 2, stroke / 2)
            val arcSize = Size(diameter, diameter)
            drawArc(colors.goodContainer, -90f, 360f, false, topLeft, arcSize, style = Stroke(stroke))
            if (score != null) {
                drawArc(colors.good, -90f, 360f * score.coerceIn(0, 100) / 100f, false, topLeft, arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(score?.toString() ?: "–", style = MaterialTheme.typography.displaySmall)
            Text(caption, style = MaterialTheme.typography.bodySmall, color = colors.textMuted)
        }
    }
}

/** Carte d'indicateur : valeur, écart à la base, statut. */
@Composable
fun MetricCard(
    label: String,
    value: String,
    unit: String,
    deltaText: String,
    statusLabel: String,
    tone: StatusTone,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    PulseCard(modifier = modifier.heightIn(min = 132.dp), onClick = onClick) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = PulseTheme.colors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(value, style = MaterialTheme.typography.headlineMedium)
            if (unit.isNotEmpty()) {
                Spacer(Modifier.width(4.dp))
                Text(unit, style = MaterialTheme.typography.bodySmall, color = PulseTheme.colors.textMuted, modifier = Modifier.padding(bottom = 4.dp))
            }
        }
        Text(deltaText, style = MaterialTheme.typography.bodySmall, color = PulseTheme.colors.textMuted, maxLines = 1)
        Spacer(Modifier.height(10.dp))
        StatusChip(statusLabel, tone)
    }
}

/** Bandeau de vigilance : informe sans alarmer. */
@Composable
fun AlertBanner(title: String, text: String, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    val colors: PulseColors = PulseTheme.colors
    PulseCard(modifier = modifier, onClick = onClick, container = colors.watchContainer, border = colors.watch.copy(alpha = 0.4f)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(Icons.Outlined.Visibility, contentDescription = null, tint = colors.watch, modifier = Modifier.size(22.dp))
            Column {
                Text(title, style = MaterialTheme.typography.titleMedium, color = colors.watch)
                Spacer(Modifier.height(4.dp))
                Text(text, style = MaterialTheme.typography.bodyMedium, color = colors.text)
            }
        }
    }
}

@Composable
fun StatRow(label: String, value: String, modifier: Modifier = Modifier, valueColor: Color = PulseTheme.colors.text) {
    Row(
        modifier = modifier.fillMaxWidth().padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = PulseTheme.colors.textMuted)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = valueColor)
    }
}
