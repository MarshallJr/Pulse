package io.github.marshalljr.pulse.feature.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.marshalljr.pulse.core.analytics.EveningReport
import io.github.marshalljr.pulse.core.analytics.Formatters
import io.github.marshalljr.pulse.core.analytics.MetricAssessment
import io.github.marshalljr.pulse.core.analytics.RecoveryScore
import io.github.marshalljr.pulse.core.analytics.ReportComposer
import io.github.marshalljr.pulse.core.data.DayOverview
import io.github.marshalljr.pulse.core.designsystem.AlertBanner
import io.github.marshalljr.pulse.core.designsystem.Eyebrow
import io.github.marshalljr.pulse.core.designsystem.MetricCard
import io.github.marshalljr.pulse.core.designsystem.MetricUi
import io.github.marshalljr.pulse.core.designsystem.PulseCard
import io.github.marshalljr.pulse.core.designsystem.PulseTheme
import io.github.marshalljr.pulse.core.designsystem.ScoreRing
import io.github.marshalljr.pulse.core.designsystem.SectionHeader
import io.github.marshalljr.pulse.core.designsystem.StatRow
import io.github.marshalljr.pulse.core.designsystem.StatusChip
import io.github.marshalljr.pulse.core.designsystem.StatusTone
import io.github.marshalljr.pulse.core.model.Metric
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun TodayRoute(
    onOpenMetric: (Metric) -> Unit,
    onOpenSignals: () -> Unit,
    onOpenSettings: () -> Unit,
    viewModel: TodayViewModel = hiltViewModel(),
) {
    val state: TodayUiState by viewModel.state.collectAsStateWithLifecycle()
    TodayScreen(
        state = state,
        onRefresh = viewModel::refresh,
        onDismissMessage = viewModel::dismissMessage,
        onOpenMetric = onOpenMetric,
        onOpenSignals = onOpenSignals,
        onOpenSettings = onOpenSettings,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodayScreen(
    state: TodayUiState,
    onRefresh: () -> Unit,
    onDismissMessage: () -> Unit,
    onOpenMetric: (Metric) -> Unit,
    onOpenSignals: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    PullToRefreshBox(isRefreshing = state.isRefreshing, onRefresh = onRefresh, modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { TopBar(onRefresh = onRefresh, onOpenSignals = onOpenSignals) }
            val overview: DayOverview = state.overview ?: return@LazyColumn
            item { Header(overview) }
            state.message?.let { message ->
                item { MessageCard(message, onDismissMessage) }
            }
            if (!overview.settings.apiKeyConfigured) {
                item { ConnectCard(onOpenSettings) }
                return@LazyColumn
            }
            if (state.showEveningReport && overview.analysis.hasNightData) {
                item { EveningCard(overview) }
            }
            item { ScoreCard(overview) }
            overview.openSignal?.let { signal ->
                item {
                    AlertBanner(
                        title = "Quelques signaux à surveiller",
                        text = ReportComposer.signalExplanation(signal),
                        onClick = onOpenSignals,
                    )
                }
            }
            item { SectionHeader("Tes indicateurs de la nuit") }
            Metric.TODAY_CARDS.chunked(2).forEach { pair ->
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        pair.forEach { metric ->
                            val assessment: MetricAssessment = overview.analysis.assessments.getValue(metric)
                            MetricCard(
                                label = metric.label,
                                value = MetricUi.value(assessment),
                                unit = MetricUi.unit(metric),
                                deltaText = MetricUi.deltaText(assessment),
                                statusLabel = MetricUi.statusLabel(assessment),
                                tone = MetricUi.tone(assessment.status),
                                modifier = Modifier.weight(1f),
                                onClick = { onOpenMetric(metric) },
                            )
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
            item { ActivityCard(overview) }
        }
    }
}

@Composable
private fun TopBar(onRefresh: () -> Unit, onOpenSignals: () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(modifier = Modifier.weight(1f)) {
            Text("pulse", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
            Text(".", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold, color = PulseTheme.colors.good)
        }
        IconButton(onClick = onOpenSignals) { Icon(Icons.Outlined.History, contentDescription = "Historique des signaux") }
        IconButton(onClick = onRefresh) { Icon(Icons.Outlined.Refresh, contentDescription = "Synchroniser") }
    }
}

private val DAY_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.FRANCE)
private val TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.FRANCE)

@Composable
private fun Header(overview: DayOverview) {
    Column {
        Eyebrow(overview.date.format(DAY_FORMAT))
        Text("Bonjour", style = MaterialTheme.typography.headlineMedium)
        Text(freshness(overview), style = MaterialTheme.typography.bodySmall, color = PulseTheme.colors.textMuted)
    }
}

private fun freshness(overview: DayOverview): String {
    val sync = overview.sync
    if (sync.needsReconnect) return "Garmin refuse la clé : reconnecte-la dans les réglages."
    val last: Instant = sync.lastSuccessAt ?: return "Pas encore synchronisé."
    val time: String = TIME_FORMAT.format(last.atZone(ZoneId.systemDefault()))
    val night: String = if (sync.nightDataUntil == overview.date) {
        "Nuit reçue"
    } else {
        "En attente de la synchro de ta montre"
    }
    val stale: String = if (Duration.between(last, Instant.now()).toHours() >= 6) " · données anciennes" else ""
    return "$night · dernière synchro $time$stale"
}

@Composable
private fun ScoreCard(overview: DayOverview) {
    val score: RecoveryScore = overview.analysis.score
    PulseCard(container = PulseTheme.colors.surfaceRaised) {
        Eyebrow("Récupération · ce matin")
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            ScoreRing(score = (score as? RecoveryScore.Available)?.value)
            Spacer(Modifier.width(16.dp))
            Column {
                Text(ReportComposer.scoreHeadline(score), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text(
                    ReportComposer.morningSummary(overview.analysis, overview.openSignal),
                    style = MaterialTheme.typography.bodyMedium,
                    color = PulseTheme.colors.textMuted,
                )
                Spacer(Modifier.height(8.dp))
                when (score) {
                    is RecoveryScore.Available -> {
                        val label: String = if (score.isProvisional) "${score.label.label} · provisoire" else score.label.label
                        StatusChip(label, MetricUi.tone(score.label))
                    }
                    is RecoveryScore.Calibrating -> StatusChip("Calibration ${score.nightsAvailable}/${score.nightsRequired}", StatusTone.PENDING)
                    is RecoveryScore.Unavailable -> StatusChip("Indisponible", StatusTone.NEUTRAL)
                }
            }
        }
    }
}

@Composable
private fun EveningCard(overview: DayOverview) {
    val report: EveningReport = ReportComposer.eveningReport(overview.analysis, overview.steps, overview.intensityMinutes, overview.openSignal)
    PulseCard {
        Eyebrow("Rapport du soir")
        Spacer(Modifier.height(10.dp))
        ReportLine("Ce qui était normal", report.normal, StatusTone.GOOD, "Stable")
        Spacer(Modifier.height(12.dp))
        ReportLine("Ce qui sortait de l'ordinaire", report.unusual, StatusTone.WATCH, "À noter")
        Spacer(Modifier.height(12.dp))
        ReportLine("Une piste pour cette nuit", report.tip, StatusTone.GOOD, "Conseil")
    }
}

@Composable
private fun ReportLine(title: String, text: String, tone: StatusTone, chip: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        StatusChip(chip, tone)
    }
    Spacer(Modifier.height(6.dp))
    Text(text, style = MaterialTheme.typography.bodyMedium, color = PulseTheme.colors.textMuted)
}

@Composable
private fun ActivityCard(overview: DayOverview) {
    PulseCard {
        Text("Aujourd'hui", style = MaterialTheme.typography.titleMedium)
        StatRow("Pas", overview.steps?.let { Formatters.number(it, 0) } ?: "–")
        StatRow("Minutes d'intensité", overview.intensityMinutes?.let { "${Formatters.number(it, 0)} min" } ?: "–")
        StatRow("Stress moyen", overview.dayStress?.let { "${Formatters.number(it, 0)} / 100" } ?: "–")
        val high = overview.bodyBatteryHigh
        val low = overview.bodyBatteryLow
        StatRow("Body Battery", if (high != null && low != null) "${high.toInt()} → ${low.toInt()}" else "–")
        StatRow(
            "Dette de sommeil (7 nuits)",
            if (overview.sleepDebt.nightsCounted == 0) "–" else Formatters.duration(overview.sleepDebt.debtMinutes),
        )
    }
}

@Composable
private fun ConnectCard(onOpenSettings: () -> Unit) {
    PulseCard(container = PulseTheme.colors.surfaceRaised) {
        Text("Connecte ta montre", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(6.dp))
        Text(
            "Crée une clé Personal API sur Garmin Connect (web) : Réglages > Personal API Key, puis colle-la dans Pulse.",
            style = MaterialTheme.typography.bodyMedium,
            color = PulseTheme.colors.textMuted,
        )
        TextButton(onClick = onOpenSettings) { Text("Ajouter ma clé") }
    }
}

@Composable
private fun MessageCard(message: String, onDismiss: () -> Unit) {
    PulseCard(container = PulseTheme.colors.watchContainer) {
        Text(message, style = MaterialTheme.typography.bodyMedium)
        TextButton(onClick = onDismiss) { Text("OK") }
    }
}
