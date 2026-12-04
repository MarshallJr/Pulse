package io.github.marshalljr.pulse.core.designsystem

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Anneau de score en dégradé turquoise → bleu → violet. [score] null : piste vide. */
@Composable
fun GradientScoreRing(
    score: Int?,
    modifier: Modifier = Modifier,
    size: Dp = 148.dp,
    strokeWidth: Dp = 12.dp,
    caption: String = "/100",
    delta: Int? = null,
) {
    val colors: PulseColors = PulseTheme.colors
    Box(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = if (score != null) "Score de récupération $score sur 100" else "Score indisponible" },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val stroke: Float = strokeWidth.toPx()
            val diameter: Float = this.size.minDimension - stroke
            val topLeft = Offset(stroke / 2, stroke / 2)
            val arcSize = Size(diameter, diameter)
            drawArc(colors.surfaceRaised, 0f, 360f, false, topLeft, arcSize, style = Stroke(stroke))
            if (score != null && score > 0) {
                val sweep: Float = 360f * score.coerceIn(0, 100) / 100f
                rotate(-90f) {
                    drawArc(
                        brush = Brush.sweepGradient(listOf(colors.turquoise, colors.blue, colors.violet, colors.turquoise)),
                        startAngle = 0f,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(stroke, cap = StrokeCap.Round),
                    )
                }
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(score?.toString() ?: "—", style = MaterialTheme.typography.displayLarge, color = colors.text)
            Text(caption, style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
            if (delta != null && score != null) {
                DeltaLabel(text = (if (delta >= 0) "+" else "−") + kotlin.math.abs(delta), direction = Direction.of(delta.toDouble()), goodWhenUp = true)
            }
        }
    }
}

enum class Direction {
    UP, DOWN, FLAT;

    companion object {
        fun of(delta: Double, epsilon: Double = 0.0001): Direction = when {
            delta > epsilon -> UP
            delta < -epsilon -> DOWN
            else -> FLAT
        }
    }
}

/** Flèche + texte. [goodWhenUp] null : évolution neutre (couleur discrète). */
@Composable
fun DeltaLabel(text: String, direction: Direction, goodWhenUp: Boolean?, modifier: Modifier = Modifier) {
    val colors: PulseColors = PulseTheme.colors
    val good: Boolean? = when {
        goodWhenUp == null || direction == Direction.FLAT -> null
        direction == Direction.UP -> goodWhenUp
        else -> !goodWhenUp
    }
    val color: Color = when (good) {
        true -> colors.good
        false -> colors.watch
        null -> colors.textMuted
    }
    val icon: ImageVector = when (direction) {
        Direction.UP -> Icons.Outlined.ArrowUpward
        Direction.DOWN -> Icons.Outlined.ArrowDownward
        Direction.FLAT -> Icons.Outlined.Remove
    }
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(2.dp))
        Text(text, style = MaterialTheme.typography.labelMedium, color = color, maxLines = 1)
    }
}

/** Carte principale : score sur 100, interprétation, courte explication et astuce optionnelle. */
@Composable
fun HealthScoreCard(
    score: Int?,
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    delta: Int? = null,
    chipLabel: String? = null,
    chipTone: StatusTone = StatusTone.NEUTRAL,
    tip: String? = null,
    onClick: (() -> Unit)? = null,
) {
    val colors: PulseColors = PulseTheme.colors
    PulseCard(
        modifier = modifier,
        onClick = onClick,
        gradient = Brush.linearGradient(listOf(colors.violet.copy(alpha = 0.18f), Color.Transparent, colors.turquoise.copy(alpha = 0.06f))),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            GradientScoreRing(score = score, delta = delta)
            Spacer(Modifier.width(18.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.headlineSmall, color = if (score != null) colors.turquoise else colors.text)
                Spacer(Modifier.height(6.dp))
                Text(message, style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
                if (chipLabel != null) {
                    Spacer(Modifier.height(10.dp))
                    StatusChip(chipLabel, chipTone)
                }
            }
        }
        if (tip != null) {
            Spacer(Modifier.height(14.dp))
            TipRow(tip)
        }
    }
}

@Composable
fun TipRow(text: String, modifier: Modifier = Modifier, title: String? = null) {
    val colors: PulseColors = PulseTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.surfaceRaised)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.Lightbulb, contentDescription = null, tint = colors.orange, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Column {
            if (title != null) Text(title, style = MaterialTheme.typography.titleSmall, color = colors.orange)
            Text(text, style = MaterialTheme.typography.bodySmall, color = colors.text)
        }
    }
}

/**
 * Tuile compacte de la grille « Résumé de la nuit ».
 * Valeur absente : un tiret discret, sans message répété.
 */
@Composable
fun MetricTile(
    icon: ImageVector,
    tint: Color,
    value: String?,
    unit: String,
    label: String,
    modifier: Modifier = Modifier,
    tone: StatusTone? = null,
    onClick: (() -> Unit)? = null,
) {
    val colors: PulseColors = PulseTheme.colors
    val border: Color = when (tone) {
        StatusTone.WATCH -> colors.watch.copy(alpha = 0.55f)
        StatusTone.ALERT -> colors.alert.copy(alpha = 0.6f)
        else -> colors.line
    }
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(colors.surface)
            .border(1.dp, border, RoundedCornerShape(20.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .heightIn(min = 112.dp)
            .padding(horizontal = 8.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(24.dp))
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                value ?: "—",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = if (value != null) colors.text else colors.textMuted,
                maxLines = 1,
            )
            if (value != null && unit.isNotEmpty()) {
                Spacer(Modifier.width(2.dp))
                Text(unit, style = MaterialTheme.typography.bodySmall, color = colors.textMuted, modifier = Modifier.padding(bottom = 3.dp))
            }
        }
        Spacer(Modifier.height(2.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (tone == StatusTone.WATCH || tone == StatusTone.ALERT) {
                Box(Modifier.size(6.dp).clip(CircleShape).background(toneColor(tone)))
                Spacer(Modifier.width(4.dp))
            }
            Text(label, style = MaterialTheme.typography.labelMedium, color = colors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Phase de sommeil affichée dans [SleepSummary]. */
data class SleepStage(val label: String, val minutes: Double, val color: Color)

/** Durée du sommeil et répartition des phases (barre segmentée + légende). */
@Composable
fun SleepSummary(
    totalText: String,
    stages: List<SleepStage>,
    modifier: Modifier = Modifier,
    deltaText: String? = null,
    deltaDirection: Direction = Direction.FLAT,
    formatDuration: (Double) -> String,
) {
    val colors: PulseColors = PulseTheme.colors
    val total: Double = stages.sumOf { it.minutes }
    PulseCard(modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(Icons.Outlined.Bedtime, colors.violet, size = 44.dp)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(totalText, style = MaterialTheme.typography.headlineMedium)
                Text("Durée de sommeil", style = MaterialTheme.typography.bodySmall, color = colors.textMuted)
            }
            if (deltaText != null) DeltaLabel(deltaText, deltaDirection, goodWhenUp = true)
        }
        if (total > 0) {
            Spacer(Modifier.height(16.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(14.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .semantics { contentDescription = stages.joinToString { "${it.label} ${formatDuration(it.minutes)}" } },
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                stages.filter { it.minutes > 0 }.forEach { stage ->
                    Box(Modifier.weight((stage.minutes / total).toFloat()).fillMaxHeight().background(stage.color))
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                stages.forEach { stage ->
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(8.dp).clip(CircleShape).background(stage.color))
                            Spacer(Modifier.width(5.dp))
                            Text(stage.label, style = MaterialTheme.typography.labelMedium, color = colors.textMuted)
                        }
                        Text(
                            "${formatDuration(stage.minutes)} (${(stage.minutes * 100 / total).toInt()} %)",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.text,
                            modifier = Modifier.padding(start = 13.dp),
                        )
                    }
                }
            }
        }
    }
}

/** État de la synchronisation Garmin : disponible, en cours, en attente, en pause. */
enum class SyncState { SYNCED, SYNCING, WAITING, PAUSED, ERROR }

@Composable
fun SyncStatusPill(state: SyncState, text: String, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    val colors: PulseColors = PulseTheme.colors
    val tint: Color = when (state) {
        SyncState.SYNCED -> colors.good
        SyncState.SYNCING -> colors.blue
        SyncState.WAITING -> colors.textMuted
        SyncState.PAUSED -> colors.watch
        SyncState.ERROR -> colors.alert
    }
    val rotation: Float = if (state == SyncState.SYNCING) {
        val transition = rememberInfiniteTransition(label = "sync")
        val angle by transition.animateFloat(0f, -360f, infiniteRepeatable(tween(1100), RepeatMode.Restart), label = "angle")
        angle
    } else {
        0f
    }
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(colors.surface)
            .border(1.dp, colors.line, RoundedCornerShape(50))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            if (state == SyncState.ERROR) Icons.Outlined.CloudOff else Icons.Outlined.Sync,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(15.dp).rotate(rotation),
        )
        Spacer(Modifier.width(6.dp))
        Text(text, style = MaterialTheme.typography.labelMedium, color = colors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** État vide global, discret : une icône, un titre, une phrase, une action éventuelle. */
@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val colors: PulseColors = PulseTheme.colors
    PulseCard(modifier = modifier) {
        Column(modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            IconBadge(icon, colors.violet, size = 52.dp)
            Spacer(Modifier.height(12.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            Spacer(Modifier.height(4.dp))
            Text(message, style = MaterialTheme.typography.bodyMedium, color = colors.textMuted, textAlign = TextAlign.Center)
            if (actionLabel != null && onAction != null) {
                Spacer(Modifier.height(14.dp))
                PrimaryButton(actionLabel, onAction)
            }
        }
    }
}

/** Bouton principal : pilule violette en dégradé léger. */
@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    trailingArrow: Boolean = false,
) {
    val colors: PulseColors = PulseTheme.colors
    Row(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(50))
            .background(
                if (enabled) Brush.horizontalGradient(listOf(colors.violet, colors.violet.copy(alpha = 0.78f)))
                else Brush.horizontalGradient(listOf(colors.surfaceRaised, colors.surfaceRaised)),
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        val content: Color = if (enabled) Color.White else colors.textMuted
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = MaterialTheme.typography.labelLarge, color = content, modifier = if (trailingArrow) Modifier.weight(1f) else Modifier)
        if (trailingArrow) Icon(Icons.AutoMirrored.Outlined.ArrowForward, contentDescription = null, tint = content, modifier = Modifier.size(18.dp))
    }
}

@Composable
fun SecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val colors: PulseColors = PulseTheme.colors
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(50))
            .border(1.dp, colors.line, RoundedCornerShape(50))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = if (enabled) colors.text else colors.textMuted)
    }
}

/** Sélecteur de période en pilules (7 j, 14 j, 30 j, 90 j). */
@Composable
fun <T> PeriodSelector(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    val colors: PulseColors = PulseTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(50))
            .background(colors.surface)
            .border(1.dp, colors.line, RoundedCornerShape(50))
            .padding(4.dp),
    ) {
        options.forEach { (value, label) ->
            val isSelected: Boolean = value == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(50))
                    .background(if (isSelected) colors.violet else Color.Transparent)
                    .clickable { onSelect(value) }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isSelected) Color.White else colors.textMuted,
                )
            }
        }
    }
}

data class BottomNavItem(val label: String, val icon: ImageVector)

/** Navigation inférieure à quatre entrées, état actif en pilule violette. */
@Composable
fun PulseBottomNavigation(items: List<BottomNavItem>, selectedIndex: Int, onSelect: (Int) -> Unit) {
    val colors: PulseColors = PulseTheme.colors
    NavigationBar(containerColor = colors.surface, tonalElevation = 0.dp) {
        items.forEachIndexed { index, item ->
            NavigationBarItem(
                selected = index == selectedIndex,
                onClick = { onSelect(index) },
                icon = { Icon(item.icon, contentDescription = null) },
                label = { Text(item.label, style = MaterialTheme.typography.labelMedium) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = colors.violet,
                    selectedTextColor = colors.text,
                    indicatorColor = colors.violetContainer,
                    unselectedIconColor = colors.textMuted,
                    unselectedTextColor = colors.textMuted,
                ),
            )
        }
    }
}
