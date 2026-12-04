package io.github.marshalljr.pulse.feature.trends

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.marshalljr.pulse.core.analytics.Formatters
import io.github.marshalljr.pulse.core.data.HealthRepository
import io.github.marshalljr.pulse.core.data.WeekTrends
import io.github.marshalljr.pulse.core.designsystem.Eyebrow
import io.github.marshalljr.pulse.core.designsystem.PulseCard
import io.github.marshalljr.pulse.core.designsystem.PulseTheme
import io.github.marshalljr.pulse.core.designsystem.StatRow
import io.github.marshalljr.pulse.core.designsystem.StatusChip
import io.github.marshalljr.pulse.core.designsystem.StatusTone
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import javax.inject.Inject

@HiltViewModel
class TrendsViewModel @Inject constructor(repository: HealthRepository) : ViewModel() {
    val week: StateFlow<WeekTrends?> = repository.observeWeek()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

private val RANGE: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.FRANCE)

@Composable
fun TrendsRoute(viewModel: TrendsViewModel = hiltViewModel()) {
    val week: WeekTrends? by viewModel.week.collectAsStateWithLifecycle()
    TrendsScreen(week)
}

@Composable
fun TrendsScreen(week: WeekTrends?) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Eyebrow("Prendre du recul")
        Text("Ta semaine", style = MaterialTheme.typography.headlineMedium)
        if (week == null) return@Column
        Text(
            "Du ${week.days.first().format(RANGE)} au ${week.days.last().format(RANGE)}",
            style = MaterialTheme.typography.bodySmall,
            color = PulseTheme.colors.textMuted,
        )
        StepsCard(week)
        IntensityCard(week)
        SleepDebtCard(week)
        Text(
            "La régularité des heures de coucher arrivera quand les horaires de sommeil seront stockés (voir la feuille de route).",
            style = MaterialTheme.typography.bodySmall,
            color = PulseTheme.colors.textMuted,
        )
    }
}

@Composable
private fun StepsCard(week: WeekTrends) {
    val colors = PulseTheme.colors
    PulseCard {
        Row {
            Column(modifier = Modifier.weight(1f)) {
                Text("Pas quotidiens", style = MaterialTheme.typography.titleMedium)
                Text(
                    week.stepsAverage?.let { "Moyenne des jours terminés : ${Formatters.number(it, 0)} pas" } ?: "Pas encore de journée terminée",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textMuted,
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        val max: Double = (week.steps.values.maxOrNull() ?: 0.0).coerceAtLeast(1.0)
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(120.dp)
                .semantics { contentDescription = "Pas par jour cette semaine" },
        ) {
            val slot: Float = size.width / week.days.size
            val barWidth: Float = slot * 0.6f
            week.days.forEachIndexed { index, day ->
                val value: Double = week.steps[day] ?: 0.0
                val barHeight: Float = (size.height * value / max).toFloat()
                val color = if (day == week.today) colors.good else colors.good.copy(alpha = 0.45f)
                drawRoundRect(
                    color = color,
                    topLeft = Offset(index * slot + (slot - barWidth) / 2, size.height - barHeight),
                    size = Size(barWidth, barHeight),
                    cornerRadius = CornerRadius(10f, 10f),
                )
            }
        }
        Row(modifier = Modifier.fillMaxWidth()) {
            week.days.forEach { day ->
                Text(
                    day.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.FRANCE),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textMuted,
                    modifier = Modifier.weight(1f),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun IntensityCard(week: WeekTrends) {
    val goal: Int = WeekTrends.INTENSITY_GOAL_MINUTES
    val ratio: Float = (week.intensityTotal / goal).toFloat().coerceIn(0f, 1f)
    PulseCard {
        Row {
            Column(modifier = Modifier.weight(1f)) {
                Text("Minutes d'intensité", style = MaterialTheme.typography.titleMedium)
                Text("${Formatters.number(week.intensityTotal, 0)} / $goal min", style = MaterialTheme.typography.headlineMedium)
            }
            StatusChip("${(ratio * 100).toInt()} %", if (ratio >= 1f) StatusTone.GOOD else StatusTone.NEUTRAL)
        }
        Spacer(Modifier.height(8.dp))
        LinearProgressIndicator(progress = { ratio }, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(6.dp))
        val left: Double = (goal - week.intensityTotal).coerceAtLeast(0.0)
        Text(
            if (left > 0) "Il te reste ${Formatters.number(left, 0)} min pour l'objectif hebdomadaire (recommandation OMS)." else "Objectif hebdomadaire atteint.",
            style = MaterialTheme.typography.bodySmall,
            color = PulseTheme.colors.textMuted,
        )
    }
}

@Composable
private fun SleepDebtCard(week: WeekTrends) {
    PulseCard {
        Row {
            Text("Dette de sommeil", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            val debt: Double = week.sleepDebt.debtMinutes
            StatusChip(if (debt >= 120) "À réduire" else "Correcte", if (debt >= 120) StatusTone.WATCH else StatusTone.GOOD)
        }
        Text(Formatters.duration(week.sleepDebt.debtMinutes), style = MaterialTheme.typography.headlineMedium)
        Text(
            "Cumul sur les ${week.sleepDebt.nightsCounted} dernières nuits, contre un besoin de ${Formatters.duration(week.sleepNeedMinutes.toDouble())} par nuit.",
            style = MaterialTheme.typography.bodySmall,
            color = PulseTheme.colors.textMuted,
        )
        week.sleepDebt.perNightShortfall.entries.sortedBy { it.key }.forEach { (date: LocalDate, minutes: Double) ->
            StatRow(date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.FRANCE), if (minutes > 0) "−${Formatters.duration(minutes)}" else "OK")
        }
    }
}
