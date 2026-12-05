package io.github.marshalljr.pulse.feature.today

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.outlined.Watch
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.marshalljr.pulse.core.analytics.EveningReport
import io.github.marshalljr.pulse.core.analytics.Formatters
import io.github.marshalljr.pulse.core.analytics.ReportComposer
import io.github.marshalljr.pulse.core.data.DayOverview
import io.github.marshalljr.pulse.core.designsystem.AlertBanner
import io.github.marshalljr.pulse.core.designsystem.EmptyState
import io.github.marshalljr.pulse.core.designsystem.Eyebrow
import io.github.marshalljr.pulse.core.designsystem.IconBadge
import io.github.marshalljr.pulse.core.designsystem.MetricUi
import io.github.marshalljr.pulse.core.designsystem.PrimaryButton
import io.github.marshalljr.pulse.core.designsystem.PulseCard
import io.github.marshalljr.pulse.core.designsystem.PulseColors
import io.github.marshalljr.pulse.core.designsystem.PulseTheme
import io.github.marshalljr.pulse.core.designsystem.SectionHeader
import io.github.marshalljr.pulse.core.designsystem.StatusChip
import io.github.marshalljr.pulse.core.designsystem.StatusTone
import io.github.marshalljr.pulse.core.designsystem.SyncState
import io.github.marshalljr.pulse.core.designsystem.SyncStatusPill
import io.github.marshalljr.pulse.core.designsystem.TipRow
import io.github.marshalljr.pulse.core.model.Metric
import java.time.LocalDate

@Composable
fun TodayRoute(
    onOpenMetric: (Metric) -> Unit,
    onOpenNight: (LocalDate) -> Unit,
    onOpenSignals: () -> Unit,
    onOpenSettings: () -> Unit,
    viewModel: TodayViewModel = hiltViewModel(),
) {
    val state: TodayUiState by viewModel.state.collectAsStateWithLifecycle()
    TodayScreen(state, viewModel::refresh, viewModel::dismissMessage, onOpenMetric, onOpenNight, onOpenSignals, onOpenSettings)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodayScreen(
    state: TodayUiState,
    onRefresh: () -> Unit,
    onDismissMessage: () -> Unit,
    onOpenMetric: (Metric) -> Unit,
    onOpenNight: (LocalDate) -> Unit,
    onOpenSignals: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    PullToRefreshBox(isRefreshing = state.isRefreshing, onRefresh = onRefresh, modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val overview: DayOverview? = state.overview
            item { Header(state, overview, onRefresh, onOpenSettings) }
            if (overview == null) return@LazyColumn
            state.message?.let { message -> item { MessageCard(message, onDismissMessage) } }
            state.availableUpdate?.let { version ->
                item {
                    PulseCard(onClick = onOpenSettings, border = PulseTheme.colors.violet.copy(alpha = 0.5f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconBadge(Icons.Outlined.SystemUpdate, PulseTheme.colors.violet)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Pulse $version est disponible", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Mise à jour en deux taps depuis les réglages, sans perdre tes données.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = PulseTheme.colors.textMuted,
                                )
                            }
                        }
                    }
                }
            }

            if (!overview.settings.apiKeyConfigured) {
                item {
                    EmptyState(
                        icon = Icons.Outlined.Watch,
                        title = "Connecte ta montre",
                        message = "Crée une clé Personal API sur Garmin Connect (web) : Réglages > Personal API Key, puis colle-la dans Pulse.",
                        actionLabel = "Ajouter ma clé",
                        onAction = onOpenSettings,
                    )
                }
                return@LazyColumn
            }

            if (!overview.hasNight) {
                item {
                    EmptyState(
                        icon = Icons.Outlined.Bedtime,
                        title = if (state.isRefreshing) "Synchronisation en cours" else "Ta nuit n'est pas encore arrivée",
                        message = if (overview.sync.pausedUntil != null) {
                            "Garmin limite les requêtes pour le moment. Pulse reprendra automatiquement, sans rien perdre."
                        } else {
                            "Dès que ta montre aura synchronisé avec Garmin Connect, Pulse affichera ton score et le résumé de ta nuit."
                        },
                        actionLabel = if (overview.sync.pausedUntil == null && !state.isRefreshing) "Synchroniser" else null,
                        onAction = onRefresh,
                    )
                }
            } else {
                if (state.showEveningReport && overview.isToday) item { EveningCard(overview) }
                item { ScoreCard(overview, onClick = { onOpenNight(overview.date) }) }
                overview.openSignal?.let { signal ->
                    item {
                        AlertBanner(
                            title = "Quelques signaux à surveiller",
                            text = ReportComposer.signalExplanation(signal),
                            onClick = onOpenSignals,
                        )
                    }
                }
                item { SectionHeader("Résumé de la nuit", icon = Icons.Outlined.NightsStay) }
                item { NightGrid(overview, onOpenMetric) }
                item {
                    PrimaryButton(
                        text = "Voir les détails de la nuit",
                        onClick = { onOpenNight(overview.date) },
                        modifier = Modifier.fillMaxWidth(),
                        trailingArrow = true,
                    )
                }
            }
            item { SectionHeader("Aujourd'hui", icon = Icons.Outlined.WbSunny, iconTint = PulseTheme.colors.orange) }
            item { TodayCard(overview) }
        }
    }
}

@Composable
private fun Header(state: TodayUiState, overview: DayOverview?, onRefresh: () -> Unit, onOpenSettings: () -> Unit) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Eyebrow((overview?.date ?: LocalDate.now()).format(DAY_TITLE))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(state.greeting, style = MaterialTheme.typography.headlineMedium)
                    Text(" · pulse", style = MaterialTheme.typography.headlineMedium, color = PulseTheme.colors.violet)
                }
            }
            IconButton(onClick = onOpenSettings) {
                Icon(Icons.Outlined.Settings, contentDescription = "Réglages", tint = PulseTheme.colors.textMuted)
            }
        }
        if (overview != null && overview.settings.apiKeyConfigured) {
            Spacer(Modifier.height(10.dp))
            val (syncState: SyncState, text: String) = syncPill(overview.sync, overview.hasNight, state.isRefreshing)
            SyncStatusPill(syncState, text, onClick = onRefresh)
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
        TipRow(report.tip, title = "Pour cette nuit")
    }
}

@Composable
private fun ReportLine(title: String, text: String, tone: StatusTone, chip: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
        StatusChip(chip, tone)
    }
    Spacer(Modifier.height(6.dp))
    Text(text, style = MaterialTheme.typography.bodyMedium, color = PulseTheme.colors.textMuted)
}

/** Données de la journée : jamais de valeur inventée, une seule phrase si rien n'est encore arrivé. */
@Composable
private fun TodayCard(overview: DayOverview) {
    val colors: PulseColors = PulseTheme.colors
    PulseCard {
        if (!overview.hasDayData) {
            Text(
                "Les données de la journée arriveront avec la prochaine synchro de ta montre.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textMuted,
            )
            return@PulseCard
        }
        // Pas d'objectif inventé : seules les échelles naturelles (stress, Body Battery sur 100) ont une jauge.
        DayRow(Metric.STEPS, "Pas", overview.steps?.let { Formatters.number(it, 0) }, progress = null)
        DayRow(
            Metric.INTENSITY_MINUTES,
            "Minutes d'intensité",
            overview.intensityMinutes?.let { "${Formatters.number(it, 0)} min" },
            progress = null,
        )
        DayRow(Metric.DAY_STRESS, "Stress moyen", overview.dayStress?.let { "${Formatters.number(it, 0)} / 100" }, progress = overview.dayStress?.let { (it / 100).toFloat() })
        val high: Double? = overview.bodyBatteryHigh
        val low: Double? = overview.bodyBatteryLow
        DayRow(
            Metric.BODY_BATTERY_HIGH,
            "Body Battery",
            if (high != null && low != null) "${high.toInt()} → ${low.toInt()}" else high?.let { "max ${it.toInt()}" },
            progress = low?.let { (it / 100).toFloat() },
        )
        if (overview.sleepDebt.nightsCounted > 0) {
            DayRow(Metric.SLEEP_DURATION, "Dette de sommeil (7 nuits)", Formatters.duration(overview.sleepDebt.debtMinutes), progress = null)
        }
    }
}

@Composable
private fun DayRow(metric: Metric, label: String, value: String?, progress: Float?) {
    val colors: PulseColors = PulseTheme.colors
    val tint: Color = MetricUi.tint(metric)
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconBadge(MetricUi.icon(metric), tint)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row {
                Text(label, style = MaterialTheme.typography.bodyMedium, color = colors.textMuted, modifier = Modifier.weight(1f))
                Text(value ?: "—", style = MaterialTheme.typography.titleSmall, color = if (value != null) colors.text else colors.textMuted)
            }
            if (progress != null) {
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
                    color = tint,
                    trackColor = colors.surfaceRaised,
                    drawStopIndicator = {},
                )
            }
        }
    }
}

@Composable
private fun MessageCard(message: String, onDismiss: () -> Unit) {
    PulseCard(container = PulseTheme.colors.surfaceRaised) {
        Text(message, style = MaterialTheme.typography.bodyMedium)
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
            TextButton(onClick = onDismiss) { Text("OK") }
        }
    }
}
