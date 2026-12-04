package io.github.marshalljr.pulse.feature.today

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.marshalljr.pulse.core.analytics.Formatters
import io.github.marshalljr.pulse.core.analytics.MetricAssessment
import io.github.marshalljr.pulse.core.analytics.ReportComposer
import io.github.marshalljr.pulse.core.data.DayOverview
import io.github.marshalljr.pulse.core.designsystem.DeltaLabel
import io.github.marshalljr.pulse.core.designsystem.Direction
import io.github.marshalljr.pulse.core.designsystem.EmptyState
import io.github.marshalljr.pulse.core.designsystem.IconBadge
import io.github.marshalljr.pulse.core.designsystem.MetricUi
import io.github.marshalljr.pulse.core.designsystem.PulseCard
import io.github.marshalljr.pulse.core.designsystem.PulseColors
import io.github.marshalljr.pulse.core.designsystem.PulseTheme
import io.github.marshalljr.pulse.core.designsystem.SectionHeader
import io.github.marshalljr.pulse.core.designsystem.SleepStage
import io.github.marshalljr.pulse.core.designsystem.SleepSummary
import io.github.marshalljr.pulse.core.designsystem.StatusChip
import io.github.marshalljr.pulse.core.designsystem.TipRow
import io.github.marshalljr.pulse.core.model.Metric
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val ENTRY_TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.FRANCE)

private val DETAIL_ROWS: List<Metric> = listOf(
    Metric.RESTING_HR, Metric.NIGHT_HRV, Metric.NIGHT_RESPIRATION, Metric.NIGHT_SPO2,
    Metric.NIGHT_STRESS, Metric.BODY_BATTERY_CHARGE, Metric.SLEEP_SCORE, Metric.BEDTIME,
)

@Composable
fun NightDetailRoute(onBack: () -> Unit, onOpenMetric: (Metric) -> Unit, viewModel: NightDetailViewModel = hiltViewModel()) {
    val overview: DayOverview? by viewModel.overview.collectAsStateWithLifecycle()
    NightDetailScreen(viewModel.date.format(DAY_TITLE).capitalized(), overview, onBack, onOpenMetric)
}

@Composable
fun NightDetailScreen(dateTitle: String, overview: DayOverview?, onBack: () -> Unit, onOpenMetric: (Metric) -> Unit) {
    val colors: PulseColors = PulseTheme.colors
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Retour") }
            Text("Détails de la nuit", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
            Spacer(Modifier.width(48.dp))
        }
        Text(dateTitle, style = MaterialTheme.typography.titleMedium, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
        if (overview == null) return@Column
        if (!overview.hasNight) {
            EmptyState(
                icon = Icons.Outlined.Bedtime,
                title = "Pas de données pour cette nuit",
                message = "Garmin n'a pas transmis de nuit pour cette date : montre non portée, ou synchro pas encore faite.",
            )
            return@Column
        }

        ScoreCard(overview)
        SleepCard(overview)

        SectionHeader("Indicateurs détaillés")
        PulseCard {
            val rows: List<MetricAssessment> = DETAIL_ROWS.mapNotNull { overview.analysis.assessments[it]?.takeIf { a -> a.value != null } }
            rows.forEachIndexed { index, assessment ->
                IndicatorRow(assessment) { onOpenMetric(assessment.metric) }
                if (index < rows.lastIndex) HorizontalDivider(color = colors.line)
            }
        }

        if (overview.journal.isNotEmpty()) {
            SectionHeader("Ton journal ce jour-là")
            PulseCard {
                overview.journal.forEach { entry ->
                    Row(modifier = Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(entry.type.label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        Text(
                            ENTRY_TIME.format(entry.at.atZone(ZoneId.systemDefault())) + (entry.note?.let { " · $it" } ?: ""),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textMuted,
                        )
                    }
                }
            }
        }

        val tip: String = ReportComposer.eveningReport(overview.analysis, overview.steps, overview.intensityMinutes, overview.openSignal).tip
        TipRow(tip, title = "Astuce")
    }
}

@Composable
private fun SleepCard(overview: DayOverview) {
    val colors: PulseColors = PulseTheme.colors
    val total: MetricAssessment = overview.analysis.assessments.getValue(Metric.SLEEP_DURATION)
    val stages: List<SleepStage> = listOfNotNull(
        overview.value(Metric.SLEEP_DEEP)?.let { SleepStage("Profond", it, colors.violet) },
        overview.value(Metric.SLEEP_LIGHT)?.let { SleepStage("Léger", it, colors.blue) },
        overview.value(Metric.SLEEP_REM)?.let { SleepStage("Paradoxal", it, colors.turquoise) },
        overview.value(Metric.SLEEP_AWAKE)?.let { SleepStage("Éveil", it, colors.textMuted) },
    )
    val delta: Double? = total.delta
    SleepSummary(
        totalText = total.value?.let { Formatters.duration(it) } ?: "—",
        stages = stages,
        deltaText = delta?.let { "${Formatters.delta(Metric.SLEEP_DURATION, it)} vs base" },
        deltaDirection = delta?.let { Direction.of(it) } ?: Direction.FLAT,
        formatDuration = Formatters::duration,
    )
}

@Composable
private fun IndicatorRow(assessment: MetricAssessment, onClick: () -> Unit) {
    val colors: PulseColors = PulseTheme.colors
    val metric: Metric = assessment.metric
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconBadge(MetricUi.icon(metric), MetricUi.tint(metric), size = 32.dp)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(metric.label, style = MaterialTheme.typography.bodyMedium)
            MetricUi.tileTone(assessment)?.let { tone ->
                Spacer(Modifier.height(4.dp))
                StatusChip(MetricUi.statusLabel(assessment), tone)
            }
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                assessment.value?.let { Formatters.valueWithUnit(metric, it) } ?: "—",
                style = MaterialTheme.typography.titleSmall,
            )
            val delta: Double? = assessment.delta
            if (delta != null && metric != Metric.BEDTIME) {
                DeltaLabel(Formatters.delta(metric, delta), Direction.of(delta), MetricUi.goodWhenUp(metric))
            } else if (delta == null && assessment.value != null) {
                Text("base en calcul", style = MaterialTheme.typography.labelMedium, color = colors.textMuted)
            }
        }
    }
}
