package io.github.marshalljr.pulse.feature.detail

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.marshalljr.pulse.core.analytics.Baseline
import io.github.marshalljr.pulse.core.analytics.Formatters
import io.github.marshalljr.pulse.core.analytics.MetricAssessment
import io.github.marshalljr.pulse.core.data.MetricDetail
import io.github.marshalljr.pulse.core.designsystem.BaselineBandChart
import io.github.marshalljr.pulse.core.designsystem.ChartPoint
import io.github.marshalljr.pulse.core.designsystem.Eyebrow
import io.github.marshalljr.pulse.core.designsystem.MetricUi
import io.github.marshalljr.pulse.core.designsystem.PulseCard
import io.github.marshalljr.pulse.core.designsystem.PulseTheme
import io.github.marshalljr.pulse.core.designsystem.SectionHeader
import io.github.marshalljr.pulse.core.designsystem.StatRow
import io.github.marshalljr.pulse.core.designsystem.StatusChip
import io.github.marshalljr.pulse.core.model.Metric
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

private val PERIODS: List<Pair<Int, String>> = listOf(7 to "7 jours", 30 to "30 jours", 90 to "90 jours")
private val SHORT_DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM", Locale.FRANCE)

@Composable
fun MetricDetailRoute(onBack: () -> Unit, viewModel: MetricDetailViewModel = hiltViewModel()) {
    val detail: MetricDetail? by viewModel.detail.collectAsStateWithLifecycle()
    val period: Int by viewModel.selectedPeriod.collectAsStateWithLifecycle()
    MetricDetailScreen(viewModel.metric, detail, period, viewModel::selectPeriod, onBack)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MetricDetailScreen(
    metric: Metric,
    detail: MetricDetail?,
    period: Int,
    onSelectPeriod: (Int) -> Unit,
    onBack: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Retour") }
            Eyebrow("Tes indicateurs")
        }
        Text(metric.label, style = MaterialTheme.typography.headlineMedium)
        if (detail == null) return@Column
        val today: MetricAssessment = detail.today
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    today.value?.let { Formatters.valueWithUnit(metric, it) } ?: "Pas de mesure aujourd'hui",
                    style = MaterialTheme.typography.displaySmall,
                )
                Text(MetricUi.deltaText(today), style = MaterialTheme.typography.bodySmall, color = PulseTheme.colors.textMuted)
            }
            StatusChip(MetricUi.statusLabel(today), MetricUi.tone(today.status))
        }
        Spacer(Modifier.height(16.dp))
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            PERIODS.forEachIndexed { index, (days, label) ->
                SegmentedButton(
                    selected = period == days,
                    onClick = { onSelectPeriod(days) },
                    shape = SegmentedButtonDefaults.itemShape(index, PERIODS.size),
                ) { Text(label) }
            }
        }
        Spacer(Modifier.height(12.dp))
        PulseCard {
            val baseline: Baseline? = detail.baseline
            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Column {
                    Eyebrow("Médiane personnelle")
                    Text(baseline?.let { Formatters.valueWithUnit(metric, it.median) } ?: "–", style = MaterialTheme.typography.titleLarge)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Eyebrow("Plage habituelle")
                    Text(
                        baseline?.let { "${Formatters.value(metric, it.usualLow)} – ${Formatters.value(metric, it.usualHigh)}" } ?: "–",
                        style = MaterialTheme.typography.titleLarge,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            val start: LocalDate = LocalDate.now().minusDays((period - 1).toLong())
            BaselineBandChart(
                points = detail.points.map { ChartPoint(ChronoUnit.DAYS.between(start, it.date).toInt(), it.value, it.outsideBand) },
                totalDays = period,
                bandLow = baseline?.usualLow,
                bandHigh = baseline?.usualHigh,
                firstLabel = start.format(SHORT_DATE),
                lastLabel = LocalDate.now().format(SHORT_DATE),
                description = "Évolution de ${metric.label} sur $period jours avec ta plage habituelle",
            )
        }
        SectionHeader("Ce que tu peux retenir")
        PulseCard {
            Text(takeaway(detail), style = MaterialTheme.typography.bodyMedium)
        }
        Spacer(Modifier.height(12.dp))
        PulseCard {
            StatRow("Nuits dans la base", detail.baseline?.sampleSize?.toString() ?: "moins de 7")
            StatRow("Fenêtre de référence", "${detail.windowDays} jours, hors journée actuelle")
            StatRow("Valeurs hors plage sur la période", detail.points.count { it.outsideBand }.toString())
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "La plage habituelle correspond à ta médiane ± 1,5 dispersion robuste. Les nuits d'un signal et celles notées « patraque » sont exclues de la base.",
            style = MaterialTheme.typography.bodySmall,
            color = PulseTheme.colors.textMuted,
        )
        Spacer(Modifier.height(24.dp))
    }
}

private fun takeaway(detail: MetricDetail): String {
    val baseline: Baseline = detail.baseline
        ?: return "Pulse a besoin d'au moins 7 nuits pour calculer ta plage habituelle. Continue de porter ta montre la nuit."
    val recentOutside: Int = detail.points.takeLast(3).count { it.outsideBand }
    val range = "${Formatters.value(detail.metric, baseline.usualLow)}–${Formatters.valueWithUnit(detail.metric, baseline.usualHigh)}"
    return when {
        recentOutside >= 2 -> "Plusieurs mesures récentes sortent de ta plage habituelle ($range). Observe la tendance et tiens compte de ton ressenti."
        recentOutside == 1 -> "Une mesure récente sort de ta plage habituelle ($range). Une variation isolée n'est pas forcément significative."
        else -> "Tes mesures récentes restent dans ta plage habituelle ($range)."
    }
}
