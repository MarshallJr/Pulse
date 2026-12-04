package io.github.marshalljr.pulse.core.analytics

import io.github.marshalljr.pulse.core.model.Metric
import kotlin.math.min
import kotlin.math.roundToInt

enum class RecoveryLabel(val label: String) {
    EXCELLENT("Excellente"),
    CORRECT("Correcte"),
    REDUCED("En retrait"),
    LOW("Basse"),
    ;

    companion object {
        fun of(score: Int): RecoveryLabel = when {
            score >= 80 -> EXCELLENT
            score >= 65 -> CORRECT
            score >= 50 -> REDUCED
            else -> LOW
        }
    }
}

/** Contribution d'un indicateur au score. */
data class ScoreComponent(
    val metric: Metric,
    val weight: Double,
    val subScore: Double,
)

sealed interface RecoveryScore {
    data class Available(
        val value: Int,
        val label: RecoveryLabel,
        /** Part du poids total réellement disponible cette nuit (0..1). */
        val confidence: Double,
        val isProvisional: Boolean,
        val components: List<ScoreComponent>,
    ) : RecoveryScore

    /** Pas encore assez de nuits pour une base. */
    data class Calibrating(val nightsAvailable: Int, val nightsRequired: Int) : RecoveryScore

    /** Données de la nuit absentes ou trop partielles. */
    data class Unavailable(val reason: String) : RecoveryScore
}

/**
 * Score de récupération : compare la nuit à la base personnelle.
 * Une nuit exactement dans la moyenne vaut [NEUTRAL] ; chaque dispersion d'écart déplace le score de [POINTS_PER_SIGMA].
 */
class RecoveryScoreCalculator(
    private val weights: Map<Metric, Double> = DEFAULT_WEIGHTS,
) {
    fun compute(
        assessments: Map<Metric, MetricAssessment>,
        sleepNeedMinutes: Int,
        nightsAvailable: Int,
    ): RecoveryScore {
        val usable: List<Pair<Metric, MetricAssessment>> = weights.keys.mapNotNull { metric ->
            assessments[metric]?.takeIf { it.concernZ != null }?.let { metric to it }
        }
        if (usable.isEmpty()) {
            val anyNightData: Boolean = weights.keys.any { assessments[it]?.value != null }
            return if (anyNightData && nightsAvailable < Baseline.MIN_SAMPLE) {
                RecoveryScore.Calibrating(nightsAvailable, Baseline.MIN_SAMPLE)
            } else if (anyNightData) {
                RecoveryScore.Unavailable("Base personnelle incomplète pour cette nuit.")
            } else {
                RecoveryScore.Unavailable("Pas encore de données pour la nuit dernière.")
            }
        }
        val totalWeight: Double = weights.values.sum()
        val availableWeight: Double = usable.sumOf { (metric, _) -> weights.getValue(metric) }
        val confidence: Double = availableWeight / totalWeight
        if (confidence < MIN_CONFIDENCE) {
            return RecoveryScore.Unavailable("Données de la nuit trop partielles pour un score fiable.")
        }
        val components: List<ScoreComponent> = usable.map { (metric, assessment) ->
            ScoreComponent(metric, weights.getValue(metric), subScore(metric, assessment, sleepNeedMinutes))
        }
        val weighted: Double = components.sumOf { it.weight * it.subScore } / availableWeight
        val value: Int = weighted.roundToInt().coerceIn(0, 100)
        return RecoveryScore.Available(
            value = value,
            label = RecoveryLabel.of(value),
            confidence = confidence,
            isProvisional = usable.any { (_, assessment) -> assessment.isProvisional },
            components = components,
        )
    }

    private fun subScore(metric: Metric, assessment: MetricAssessment, sleepNeedMinutes: Int): Double {
        val goodZ: Double = (-(assessment.concernZ ?: 0.0)).coerceAtMost(maxGoodZ(metric))
        var score: Double = (NEUTRAL + POINTS_PER_SIGMA * goodZ).coerceIn(0.0, 100.0)
        val value: Double? = assessment.value
        if (metric == Metric.SLEEP_DURATION && value != null && sleepNeedMinutes > 0 && value < sleepNeedMinutes) {
            // Sous le besoin de sommeil, la durée ne peut pas dépasser une note proportionnelle au manque.
            score = min(score, NEUTRAL * value / sleepNeedMinutes)
        }
        return score
    }

    /** Une respiration plus basse que d'habitude n'est pas « meilleure » : son bonus est plafonné. */
    private fun maxGoodZ(metric: Metric): Double = if (metric == Metric.NIGHT_RESPIRATION) 0.5 else 2.0

    companion object {
        const val NEUTRAL: Double = 70.0
        const val POINTS_PER_SIGMA: Double = 15.0
        const val MIN_CONFIDENCE: Double = 0.7

        /** La Body Battery intègre déjà stress et VFC : recharge + stress nocturne plafonnés à 30 %. */
        val DEFAULT_WEIGHTS: Map<Metric, Double> = mapOf(
            Metric.RESTING_HR to 0.30,
            Metric.SLEEP_DURATION to 0.15,
            Metric.SLEEP_QUALITY to 0.15,
            Metric.BODY_BATTERY_CHARGE to 0.20,
            Metric.NIGHT_STRESS to 0.10,
            Metric.NIGHT_RESPIRATION to 0.10,
        )
    }
}
