package io.github.marshalljr.pulse.core.analytics

import io.github.marshalljr.pulse.core.model.Metric
import io.github.marshalljr.pulse.core.model.MetricFamily
import io.github.marshalljr.pulse.core.model.MetricHistory
import io.github.marshalljr.pulse.core.model.Sensitivity
import java.time.LocalDate

/** Analyse complète d'une date : statut de chaque indicateur et score de récupération. */
data class DailyAnalysis(
    val date: LocalDate,
    val assessments: Map<Metric, MetricAssessment>,
    val score: RecoveryScore,
    /** Nombre de nuits disponibles pour la base de la FC au repos (sert à l'état « Calibration »). */
    val baselineNights: Int,
) {
    val flaggedPhysiological: List<MetricAssessment>
        get() = assessments.values.filter { it.metric.family == MetricFamily.PHYSIOLOGICAL && it.status.isFlagged }

    val hasNightData: Boolean
        get() = assessments.values.any { it.metric.isNightly && it.value != null }

    companion object {
        /** Version de l'algorithme, stockée avec chaque score pour recalculer l'historique quand elle change. */
        const val ALGORITHM_VERSION: Int = 1
    }
}

class DailyAnalysisEngine(
    private val baselineCalculator: BaselineCalculator = BaselineCalculator(),
    private val assessor: MetricAssessor = MetricAssessor(),
    private val scoreCalculator: RecoveryScoreCalculator = RecoveryScoreCalculator(),
) {
    fun analyze(
        date: LocalDate,
        history: MetricHistory,
        sensitivity: Sensitivity,
        sleepNeedMinutes: Int,
        windowDays: Int,
        excludedDates: Set<LocalDate> = emptySet(),
    ): DailyAnalysis {
        val assessments: Map<Metric, MetricAssessment> = Metric.entries.associateWith { metric ->
            val baseline: Baseline? = baselineCalculator.compute(history, metric, date, windowDays, excludedDates)
            assessor.assess(metric, history.value(metric, date), baseline, sensitivity)
        }
        val nights: Int = baselineCalculator.availableSamples(history, Metric.RESTING_HR, date, windowDays, excludedDates)
        return DailyAnalysis(
            date = date,
            assessments = assessments,
            score = scoreCalculator.compute(assessments, sleepNeedMinutes, nights),
            baselineNights = nights,
        )
    }
}
