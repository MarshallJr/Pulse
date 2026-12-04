package io.github.marshalljr.pulse.core.analytics

import io.github.marshalljr.pulse.core.model.JournalEntry
import io.github.marshalljr.pulse.core.model.JournalType
import io.github.marshalljr.pulse.core.model.Metric
import io.github.marshalljr.pulse.core.model.MetricFamily
import io.github.marshalljr.pulse.core.model.Sensitivity
import io.github.marshalljr.pulse.core.model.Signal
import io.github.marshalljr.pulse.core.model.SignalReason
import java.time.LocalDate
import java.time.ZoneId

/** Signal à créer. */
data class SignalDraft(
    val openedOn: LocalDate,
    val lastSeenOn: LocalDate,
    val metrics: Set<Metric>,
    val reasons: List<SignalReason>,
    val explainedBy: Set<JournalType>,
)

sealed interface SignalDecision {
    data object None : SignalDecision
    data class Open(val draft: SignalDraft) : SignalDecision
    data class Update(val signal: Signal) : SignalDecision
    data class Close(val signal: Signal) : SignalDecision
}

/**
 * Détecte les signaux : plusieurs indicateurs physiologiques hors de la plage habituelle
 * sur plusieurs nuits consécutives. Une nuit isolée n'ouvre jamais de signal.
 */
class SignalDetector {

    fun evaluate(
        today: LocalDate,
        analyses: Map<LocalDate, DailyAnalysis>,
        openSignal: Signal?,
        journal: List<JournalEntry>,
        sensitivity: Sensitivity,
        zone: ZoneId,
    ): SignalDecision {
        return if (openSignal != null) {
            followOpenSignal(today, analyses, openSignal)
        } else {
            detectNewSignal(today, analyses, journal, sensitivity, zone)
        }
    }

    private fun followOpenSignal(
        today: LocalDate,
        analyses: Map<LocalDate, DailyAnalysis>,
        signal: Signal,
    ): SignalDecision {
        val todayFlags: List<MetricAssessment> = flagged(analyses[today])
        if (todayFlags.isNotEmpty()) {
            val known: Set<Pair<Metric, LocalDate>> = signal.reasons.mapTo(mutableSetOf()) { it.metric to it.date }
            val newReasons: List<SignalReason> = todayFlags
                .mapNotNull { reasonOf(it, today) }
                .filter { (it.metric to it.date) !in known }
            return SignalDecision.Update(
                signal.copy(
                    lastSeenOn = maxOf(signal.lastSeenOn, today),
                    metrics = signal.metrics + todayFlags.map { it.metric },
                    reasons = signal.reasons + newReasons,
                ),
            )
        }
        val cleanNights: Int = listOf(today, today.minusDays(1)).count { date ->
            val analysis: DailyAnalysis? = analyses[date]
            analysis != null && analysis.hasNightData && flagged(analysis).isEmpty() && date > signal.lastSeenOn
        }
        return if (cleanNights == CLEAN_NIGHTS_TO_CLOSE) {
            SignalDecision.Close(signal.copy(closedOn = today))
        } else {
            SignalDecision.None
        }
    }

    private fun detectNewSignal(
        today: LocalDate,
        analyses: Map<LocalDate, DailyAnalysis>,
        journal: List<JournalEntry>,
        sensitivity: Sensitivity,
        zone: ZoneId,
    ): SignalDecision {
        val multiMetricNights: List<LocalDate> = streakEndingOn(today) { date ->
            flagged(analyses[date]).size >= MIN_METRICS_PER_NIGHT
        }
        var nights: List<LocalDate> = emptyList()
        var involved: Set<Metric> = emptySet()
        if (multiMetricNights.size >= sensitivity.qualifyingNights) {
            nights = multiMetricNights
            involved = nights.flatMapTo(mutableSetOf()) { date -> flagged(analyses[date]).map { it.metric } }
        } else if (sensitivity != Sensitivity.LENIENT) {
            for (metric in PHYSIOLOGICAL) {
                val unusualNights: List<LocalDate> = streakEndingOn(today) { date ->
                    flagged(analyses[date]).any { it.metric == metric && it.status == MetricStatus.UNUSUAL }
                }
                if (unusualNights.size >= SINGLE_METRIC_UNUSUAL_NIGHTS) {
                    nights = unusualNights
                    involved = setOf(metric)
                    break
                }
            }
        }
        if (nights.isEmpty()) return SignalDecision.None

        val reasons: List<SignalReason> = nights.sorted().flatMap { date ->
            flagged(analyses[date]).filter { it.metric in involved }.mapNotNull { reasonOf(it, date) }
        }
        val firstNight: LocalDate = nights.min()
        return SignalDecision.Open(
            SignalDraft(
                openedOn = today,
                lastSeenOn = today,
                metrics = involved,
                reasons = reasons,
                explainedBy = confoundersBetween(journal, firstNight.minusDays(1), today.minusDays(1), zone),
            ),
        )
    }

    /** Dates consécutives (sans trou) se terminant à [end] et vérifiant [predicate], de la plus récente à la plus ancienne. */
    private fun streakEndingOn(end: LocalDate, predicate: (LocalDate) -> Boolean): List<LocalDate> {
        val streak: MutableList<LocalDate> = mutableListOf()
        var date: LocalDate = end
        while (predicate(date) && streak.size < MAX_STREAK) {
            streak.add(date)
            date = date.minusDays(1)
        }
        return streak
    }

    /** Indicateurs physiologiques hors plage, en ignorant les bases provisoires (moins de 14 nuits). */
    private fun flagged(analysis: DailyAnalysis?): List<MetricAssessment> =
        analysis?.flaggedPhysiological?.filter { !it.isProvisional }.orEmpty()

    private fun reasonOf(assessment: MetricAssessment, date: LocalDate): SignalReason? {
        val baseline: Baseline = assessment.baseline ?: return null
        val value: Double = assessment.value ?: return null
        return SignalReason(
            metric = assessment.metric,
            date = date,
            value = value,
            baselineMedian = baseline.median,
            usualLow = baseline.usualLow,
            usualHigh = baseline.usualHigh,
            zScore = assessment.zScore ?: 0.0,
        )
    }

    companion object {
        const val MIN_METRICS_PER_NIGHT: Int = 2
        const val SINGLE_METRIC_UNUSUAL_NIGHTS: Int = 3
        const val CLEAN_NIGHTS_TO_CLOSE: Int = 2
        private const val MAX_STREAK: Int = 14

        val PHYSIOLOGICAL: List<Metric> = Metric.entries.filter { it.family == MetricFamily.PHYSIOLOGICAL }

        /** Entrées du journal pouvant expliquer un écart (alcool, café tardif, sport), datées entre [from] et [to] inclus. */
        fun confoundersBetween(
            journal: List<JournalEntry>,
            from: LocalDate,
            to: LocalDate,
            zone: ZoneId,
        ): Set<JournalType> = journal
            .filter { it.type.isConfounder }
            .filter { entry ->
                val day: LocalDate = entry.at.atZone(zone).toLocalDate()
                !day.isBefore(from) && !day.isAfter(to)
            }
            .mapTo(sortedSetOf()) { it.type }
    }
}
