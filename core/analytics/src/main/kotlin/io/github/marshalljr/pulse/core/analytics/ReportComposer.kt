package io.github.marshalljr.pulse.core.analytics

import io.github.marshalljr.pulse.core.model.JournalType
import io.github.marshalljr.pulse.core.model.Metric
import io.github.marshalljr.pulse.core.model.MetricFamily
import io.github.marshalljr.pulse.core.model.Signal
import java.time.temporal.ChronoUnit

/** Rapport du soir en trois parties. */
data class EveningReport(
    val normal: String,
    val unusual: String,
    val tip: String,
)

/**
 * Rédige les textes de l'appli à partir des analyses. Ton calme : on décrit des écarts,
 * jamais un état de santé.
 */
object ReportComposer {

    fun scoreHeadline(score: RecoveryScore): String = when (score) {
        is RecoveryScore.Available -> "Récupération ${score.label.label.lowercase()}"
        is RecoveryScore.Calibrating -> "Calibration en cours"
        is RecoveryScore.Unavailable -> "Score indisponible"
    }

    fun morningSummary(analysis: DailyAnalysis, openSignal: Signal?): String {
        val score: RecoveryScore = analysis.score
        if (score is RecoveryScore.Calibrating) {
            return "Pulse apprend tes habitudes : ${score.nightsAvailable}/${score.nightsRequired} nuits enregistrées. " +
                "Le score apparaîtra ensuite."
        }
        if (score is RecoveryScore.Unavailable) {
            return score.reason + " Synchronise ta montre avec Garmin Connect."
        }
        if (openSignal != null) {
            val nights: Long = ChronoUnit.DAYS.between(openSignal.openedOn, analysis.date) + firstStreakLength(openSignal)
            return "Plusieurs indicateurs restent au-dessus de tes habitudes (${nights} nuits). " +
                "Lève le pied aujourd'hui et observe ton ressenti."
        }
        val flagged: List<MetricAssessment> = analysis.assessments.values
            .filter { it.metric in Metric.NIGHTLY && it.status.isFlagged }
        return when {
            flagged.isEmpty() -> "Tes indicateurs de la nuit sont dans tes habitudes."
            flagged.size == 1 -> {
                val item: MetricAssessment = flagged.single()
                "${item.metric.label} ${directionWord(item)} ta base (${Formatters.delta(item.metric, item.delta ?: 0.0)}). Le reste est dans tes habitudes."
            }
            else -> "${listLabels(flagged)} s'écartent de ta base. Une nuit isolée n'est pas forcément significative."
        }
    }

    fun eveningReport(night: DailyAnalysis, steps: Double?, intensityMinutes: Double?, openSignal: Signal?): EveningReport {
        val nightly: List<MetricAssessment> = night.assessments.values.filter { it.metric in Metric.TODAY_CARDS && it.value != null }
        val usual: List<MetricAssessment> = nightly.filter { it.status == MetricStatus.USUAL }
        val flagged: List<MetricAssessment> = nightly.filter { it.status.isFlagged }

        val activity: String = buildString {
            if (steps != null) append(" Tu as cumulé ${Formatters.number(steps, 0)} pas")
            if (intensityMinutes != null) {
                append(if (steps != null) " et " else " Tu as fait ")
                append("${Formatters.number(intensityMinutes, 0)} min d'intensité")
            }
            if (steps != null || intensityMinutes != null) append(".")
        }
        val normal: String = if (usual.isEmpty()) {
            "Peu d'indicateurs disponibles cette nuit.$activity"
        } else {
            "${listLabels(usual)} ${if (usual.size > 1) "sont restés" else "est resté"} proches de tes habitudes.$activity"
        }
        val unusual: String = if (flagged.isEmpty()) {
            "Rien de particulier : aucune valeur hors de ta plage habituelle."
        } else {
            flagged.joinToString(" ") { "${it.metric.label} : ${Formatters.delta(it.metric, it.delta ?: 0.0)} par rapport à ta base." } +
                if (openSignal != null) " Ce n'est pas la première nuit." else ""
        }
        val tip: String = when {
            openSignal != null || flagged.size >= 2 ->
                "Privilégie une soirée calme, hydrate-toi et garde ton heure de coucher habituelle. Observe comment tu te sens demain."
            flagged.any { it.metric == Metric.SLEEP_DURATION } ->
                "Ta nuit a été plus courte que d'habitude : essaie de te coucher un peu plus tôt ce soir."
            else -> "Continue sur ce rythme : garde une heure de coucher régulière."
        }
        return EveningReport(normal, unusual, tip)
    }

    fun signalTitle(signal: Signal): String =
        if (signal.metrics.size >= 2) "Variations sur plusieurs nuits" else "${signal.metrics.first().label} : écart persistant"

    fun signalExplanation(signal: Signal): String {
        val latest = signal.reasons.groupBy { it.metric }.mapValues { (_, reasons) -> reasons.maxBy { it.date } }
        val parts: List<String> = latest.values.map { reason ->
            "${reason.metric.label} ${Formatters.valueWithUnit(reason.metric, reason.value)} " +
                "(ta plage habituelle : ${Formatters.value(reason.metric, reason.usualLow)}–${Formatters.valueWithUnit(reason.metric, reason.usualHigh)})"
        }
        val context: String = explanationContext(signal.explainedBy)
        return parts.joinToString(" · ") + if (context.isNotEmpty()) ". $context" else "."
    }

    fun explanationContext(explainedBy: Set<JournalType>): String {
        if (explainedBy.isEmpty()) return ""
        val labels: String = explainedBy.joinToString(", ") { it.label.lowercase() }
        return "Tu as noté : $labels. C'est une cause fréquente de FC au repos ou de stress nocturne plus élevés."
    }

    private fun directionWord(assessment: MetricAssessment): String =
        if ((assessment.delta ?: 0.0) >= 0) "est au-dessus de" else "est en dessous de"

    private fun listLabels(items: List<MetricAssessment>): String {
        val labels: List<String> = items.map { it.metric.label }
        return when (labels.size) {
            0 -> ""
            1 -> labels.single()
            else -> labels.dropLast(1).joinToString(", ") + " et " + labels.last()
        }
    }

    /** Nombre de nuits de la série qui a ouvert le signal (au moins 2). */
    private fun firstStreakLength(signal: Signal): Long {
        val nights: Int = signal.reasons.filter { it.date <= signal.openedOn }.map { it.date }.distinct().size
        return maxOf(nights, 1).toLong()
    }

    /** Indicateurs pouvant contribuer à un signal. */
    val physiological: List<Metric> = Metric.entries.filter { it.family == MetricFamily.PHYSIOLOGICAL }
}
