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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.marshalljr.pulse.core.analytics.Formatters
import io.github.marshalljr.pulse.core.analytics.RecoveryScoreCalculator
import io.github.marshalljr.pulse.core.data.HealthRepository
import io.github.marshalljr.pulse.core.data.TrendSeries
import io.github.marshalljr.pulse.core.data.TrendsData
import io.github.marshalljr.pulse.core.data.WeekTrends
import io.github.marshalljr.pulse.core.designsystem.ChartFormats
import io.github.marshalljr.pulse.core.designsystem.ChartPoint
import io.github.marshalljr.pulse.core.designsystem.Direction
import io.github.marshalljr.pulse.core.designsystem.Eyebrow
import io.github.marshalljr.pulse.core.designsystem.MetricUi
import io.github.marshalljr.pulse.core.designsystem.PeriodSelector
import io.github.marshalljr.pulse.core.designsystem.PulseCard
import io.github.marshalljr.pulse.core.designsystem.PulseColors
import io.github.marshalljr.pulse.core.designsystem.PulseTheme
import io.github.marshalljr.pulse.core.designsystem.ScoreIcon
import io.github.marshalljr.pulse.core.designsystem.SectionHeader
import io.github.marshalljr.pulse.core.designsystem.StatRow
import io.github.marshalljr.pulse.core.designsystem.StatusChip
import io.github.marshalljr.pulse.core.designsystem.StatusTone
import io.github.marshalljr.pulse.core.designsystem.TrendCard
import io.github.marshalljr.pulse.core.model.Metric
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class TrendsViewModel @Inject constructor(repository: HealthRepository) : ViewModel() {
    private val period = MutableStateFlow(7)
    val selectedPeriod: StateFlow<Int> = period.asStateFlow()

    val trends: StateFlow<TrendsData?> = period
        .flatMapLatest { days -> repository.observeTrends(days) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun select(days: Int) {
        period.value = days
    }
}

private val PERIODS: List<Pair<Int, String>> = listOf(7 to "7 j", 14 to "14 j", 30 to "30 j", 90 to "90 j")
private val RANGE: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM", Locale.FRANCE)

@Composable
fun TrendsRoute(onOpenMetric: (Metric) -> Unit, viewModel: TrendsViewModel = hiltViewModel()) {
    val trends: TrendsData? by viewModel.trends.collectAsStateWithLifecycle()
    val period: Int by viewModel.selectedPeriod.collectAsStateWithLifecycle()
    TrendsScreen(trends, period, viewModel::select, onOpenMetric)
}

@Composable
fun TrendsScreen(trends: TrendsData?, period: Int, onSelect: (Int) -> Unit, onOpenMetric: (Metric) -> Unit) {
    val colors: PulseColors = PulseTheme.colors
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Eyebrow("Prendre du recul")
        Text("Tendances", style = MaterialTheme.typography.headlineMedium)
        PeriodSelector(PERIODS, period, onSelect)
        if (trends == null) return@Column
        Text(
            "Du ${trends.from.format(RANGE)} au ${trends.to.format(RANGE)} · comparé à ta propre base. Touche ou fais glisser une courbe pour lire les valeurs.",
            style = MaterialTheme.typography.bodySmall,
            color = colors.textMuted,
        )
        ScoreTrend(trends)
        trends.series.forEach { series -> MetricTrend(series, trends, onOpenMetric) }

        SectionHeader("Ta semaine", icon = Icons.Outlined.CalendarMonth)
        StepsCard(trends.week)
        IntensityCard(trends.week)
        SleepDebtCard(trends.week)
    }
}

private fun chartPoints(series: TrendSeries, from: LocalDate): List<ChartPoint> =
    series.points.map { ChartPoint(ChronoUnit.DAYS.between(from, it.date).toInt(), it.value, it.outsideBand) }

@Composable
private fun ScoreTrend(trends: TrendsData) {
    val series: TrendSeries = trends.score
    val average: Double? = series.points.takeIf { it.isNotEmpty() }?.map { it.value }?.average()
    val neutral: Double = RecoveryScoreCalculator.NEUTRAL
    val delta: Double? = average?.minus(neutral)
    TrendCard(
        icon = ScoreIcon,
        tint = PulseTheme.colors.violet,
        title = "Score de récupération",
        value = series.latest?.value?.toInt()?.toString(),
        unit = "/100",
        points = chartPoints(series, trends.from),
        totalDays = trends.days,
        format = ChartFormats.score(trends.from),
        deltaText = average?.let { "${Formatters.number(it, 0)} en moyenne" },
        deltaDirection = delta?.let { Direction.of(it, 0.5) } ?: Direction.FLAT,
        deltaGoodWhenUp = true,
        caption = if (series.points.isEmpty()) "Le score apparaît après 7 nuits." else "Une nuit dans ta moyenne vaut ${neutral.toInt()}.",
    )
}

@Composable
private fun MetricTrend(series: TrendSeries, trends: TrendsData, onOpenMetric: (Metric) -> Unit) {
    val metric: Metric = series.metric ?: return
    val delta: Double? = series.periodDelta
    TrendCard(
        icon = MetricUi.icon(metric),
        tint = MetricUi.tint(metric),
        title = metric.label,
        value = series.latest?.value?.let { Formatters.value(metric, it) },
        unit = MetricUi.unit(metric),
        points = chartPoints(series, trends.from),
        totalDays = trends.days,
        format = ChartFormats.metric(metric, trends.from, series.baseline),
        deltaText = delta?.let { "${Formatters.delta(metric, it)} vs base" },
        deltaDirection = delta?.let { Direction.of(it, 0.05) } ?: Direction.FLAT,
        deltaGoodWhenUp = MetricUi.goodWhenUp(metric),
        bandLow = series.baseline?.usualLow,
        bandHigh = series.baseline?.usualHigh,
        caption = when {
            series.points.isEmpty() -> null
            series.baseline == null -> "Ta base se calcule après 7 nuits."
            else -> "Bande grise : ta plage habituelle. Écart : moyenne de la période vs ta base."
        },
        onClick = { onOpenMetric(metric) },
    )
}

@Composable
private fun StepsCard(week: WeekTrends) {
    val colors: PulseColors = PulseTheme.colors
    PulseCard {
        Text("Pas quotidiens", style = MaterialTheme.typography.titleSmall)
        Text(
            week.stepsAverage?.let { "Moyenne des jours terminés : ${Formatters.number(it, 0)} pas" } ?: "Pas encore de journée terminée cette semaine",
            style = MaterialTheme.typography.bodySmall,
            color = colors.textMuted,
        )
        Spacer(Modifier.height(12.dp))
        val max: Double = (week.steps.values.maxOrNull() ?: 0.0).coerceAtLeast(1.0)
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(110.dp)
                .semantics { contentDescription = "Pas par jour cette semaine" },
        ) {
            val slot: Float = size.width / week.days.size
            val barWidth: Float = slot * 0.5f
            week.days.forEachIndexed { index, day ->
                val value: Double = week.steps[day] ?: return@forEachIndexed
                val barHeight: Float = (size.height * value / max).toFloat()
                drawRoundRect(
                    color = if (day == week.today) colors.violet else colors.blue.copy(alpha = 0.55f),
                    topLeft = Offset(index * slot + (slot - barWidth) / 2, size.height - barHeight),
                    size = Size(barWidth, barHeight),
                    cornerRadius = CornerRadius(12f, 12f),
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
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun IntensityCard(week: WeekTrends) {
    val goal: Int = WeekTrends.INTENSITY_GOAL_MINUTES
    val ratio: Float = (week.intensityTotal / goal).toFloat().coerceIn(0f, 1f)
    val colors: PulseColors = PulseTheme.colors
    PulseCard {
        Row {
            Column(modifier = Modifier.weight(1f)) {
                Text("Minutes d'intensité", style = MaterialTheme.typography.titleSmall)
                Text("${Formatters.number(week.intensityTotal, 0)} / $goal min", style = MaterialTheme.typography.headlineSmall)
            }
            StatusChip("${(ratio * 100).toInt()} %", if (ratio >= 1f) StatusTone.GOOD else StatusTone.NEUTRAL)
        }
        Spacer(Modifier.height(10.dp))
        LinearProgressIndicator(
            progress = { ratio },
            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
            color = colors.orange,
            trackColor = colors.surfaceRaised,
            drawStopIndicator = {},
        )
        Spacer(Modifier.height(6.dp))
        val left: Double = (goal - week.intensityTotal).coerceAtLeast(0.0)
        Text(
            if (left > 0) "Encore ${Formatters.number(left, 0)} min pour la recommandation OMS de la semaine." else "Recommandation OMS de la semaine atteinte.",
            style = MaterialTheme.typography.bodySmall,
            color = colors.textMuted,
        )
    }
}

@Composable
private fun SleepDebtCard(week: WeekTrends) {
    val debt: Double = week.sleepDebt.debtMinutes
    PulseCard {
        Row {
            Text("Dette de sommeil", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            if (week.sleepDebt.nightsCounted > 0) {
                StatusChip(if (debt >= 120) "À réduire" else "Correcte", if (debt >= 120) StatusTone.WATCH else StatusTone.GOOD)
            }
        }
        if (week.sleepDebt.nightsCounted == 0) {
            Text("Pas encore de nuit enregistrée.", style = MaterialTheme.typography.bodySmall, color = PulseTheme.colors.textMuted)
            return@PulseCard
        }
        Text(Formatters.duration(debt), style = MaterialTheme.typography.headlineSmall)
        Text(
            "Cumul sur ${week.sleepDebt.nightsCounted} nuits, contre un besoin de ${Formatters.duration(week.sleepNeedMinutes.toDouble())} par nuit.",
            style = MaterialTheme.typography.bodySmall,
            color = PulseTheme.colors.textMuted,
        )
        week.sleepDebt.perNightShortfall.entries.sortedByDescending { it.key }.forEach { (date: LocalDate, minutes: Double) ->
            StatRow(
                date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.FRANCE).replaceFirstChar { it.titlecase(Locale.FRANCE) },
                if (minutes > 0) "−${Formatters.duration(minutes)}" else "OK",
            )
        }
    }
}
