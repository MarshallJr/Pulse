package io.github.marshalljr.pulse.feature.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.marshalljr.pulse.core.analytics.RecoveryLabel
import io.github.marshalljr.pulse.core.analytics.RecoveryScore
import io.github.marshalljr.pulse.core.analytics.ReportComposer
import io.github.marshalljr.pulse.core.data.DayOverview
import io.github.marshalljr.pulse.core.designsystem.HealthScoreCard
import io.github.marshalljr.pulse.core.designsystem.MetricTile
import io.github.marshalljr.pulse.core.designsystem.MetricUi
import io.github.marshalljr.pulse.core.designsystem.StatusTone
import io.github.marshalljr.pulse.core.designsystem.SyncState
import io.github.marshalljr.pulse.core.model.Metric
import io.github.marshalljr.pulse.core.model.SyncStatus
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

internal val DAY_TITLE: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.FRANCE)
private val CLOCK: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.FRANCE)

internal fun String.capitalized(): String = replaceFirstChar { it.titlecase(Locale.FRANCE) }

/** État de la pastille de synchronisation, jamais en contradiction avec les données affichées. */
internal fun syncPill(sync: SyncStatus, hasNight: Boolean, refreshing: Boolean): Pair<SyncState, String> {
    fun at(instant: Instant): String = CLOCK.format(instant.atZone(ZoneId.systemDefault()))
    val last: Instant? = sync.lastSuccessAt
    val paused: Instant? = sync.pausedUntil
    return when {
        refreshing -> SyncState.SYNCING to "Synchronisation…"
        sync.needsReconnect -> SyncState.ERROR to "Clé Garmin à reconnecter"
        paused != null -> SyncState.PAUSED to "Limite Garmin · reprise vers ${at(paused)}"
        last == null -> SyncState.WAITING to "Jamais synchronisé"
        !hasNight -> SyncState.WAITING to "En attente de ta montre · ${at(last)}"
        else -> SyncState.SYNCED to "Garmin synchronisé · ${at(last)}"
    }
}

/** Interprétation courte du score, dans le ton de l'appli. */
internal fun scoreTitle(score: RecoveryScore): String = when (score) {
    is RecoveryScore.Available -> when (score.label) {
        RecoveryLabel.EXCELLENT -> "Très bien !"
        RecoveryLabel.CORRECT -> "Récupération correcte"
        RecoveryLabel.REDUCED -> "En retrait"
        RecoveryLabel.LOW -> "Récupération basse"
    }
    is RecoveryScore.Calibrating -> "Calibration"
    is RecoveryScore.Unavailable -> "Score indisponible"
}

@Composable
internal fun ScoreCard(overview: DayOverview, tip: String? = null, onClick: (() -> Unit)? = null) {
    val score: RecoveryScore = overview.analysis.score
    val available: RecoveryScore.Available? = score as? RecoveryScore.Available
    val previous: Int? = overview.previousScore
    val (chip: String?, tone: StatusTone) = when (score) {
        is RecoveryScore.Available -> (if (score.isProvisional) "Provisoire" else score.label.label) to MetricUi.tone(score.label)
        is RecoveryScore.Calibrating -> "${score.nightsAvailable}/${score.nightsRequired} nuits" to StatusTone.PENDING
        is RecoveryScore.Unavailable -> null to StatusTone.NEUTRAL
    }
    HealthScoreCard(
        score = available?.value,
        title = scoreTitle(score),
        message = ReportComposer.morningSummary(overview.analysis, overview.openSignal),
        delta = if (available != null && previous != null) available.value - previous else null,
        chipLabel = chip,
        chipTone = tone,
        tip = tip,
        onClick = onClick,
    )
}

/** Grille 3 × 2 du résumé de la nuit. */
@Composable
internal fun NightGrid(overview: DayOverview, onOpenMetric: (Metric) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        NIGHT_TILES.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { metric ->
                    val assessment = overview.analysis.assessments.getValue(metric)
                    MetricTile(
                        icon = MetricUi.icon(metric),
                        tint = MetricUi.tint(metric),
                        value = MetricUi.valueOrNull(assessment),
                        unit = MetricUi.unit(metric),
                        label = MetricUi.shortLabel(metric),
                        tone = MetricUi.tileTone(assessment),
                        modifier = Modifier.weight(1f),
                        onClick = { onOpenMetric(metric) },
                    )
                }
            }
        }
    }
}

internal val NIGHT_TILES: List<Metric> = listOf(
    Metric.SLEEP_DURATION, Metric.RESTING_HR, Metric.BODY_BATTERY_CHARGE,
    Metric.NIGHT_SPO2, Metric.NIGHT_RESPIRATION, Metric.NIGHT_STRESS,
)
