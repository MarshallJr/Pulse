package io.github.marshalljr.pulse.core.analytics

import io.github.marshalljr.pulse.core.model.Concern
import io.github.marshalljr.pulse.core.model.Metric
import io.github.marshalljr.pulse.core.model.Sensitivity

enum class MetricStatus(val label: String) {
    USUAL("Habituel"),
    WATCH("À surveiller"),
    UNUSUAL("Inhabituel"),
    CALIBRATING("Calibration"),
    NO_DATA("Pas de donnée"),
    ;

    val isFlagged: Boolean get() = this == WATCH || this == UNUSUAL
}

/** Évaluation d'un indicateur pour une date par rapport à la base personnelle. */
data class MetricAssessment(
    val metric: Metric,
    val value: Double?,
    val baseline: Baseline?,
    val status: MetricStatus,
    /** Valeur − médiane de la base. */
    val delta: Double?,
    val zScore: Double?,
    /** z orienté : positif quand l'écart va dans le sens préoccupant. */
    val concernZ: Double?,
) {
    val isProvisional: Boolean get() = baseline?.isProvisional ?: false
}

class MetricAssessor(
    private val thresholds: (Metric) -> MetricThresholds = MetricThresholds::forMetric,
) {
    fun assess(metric: Metric, value: Double?, baseline: Baseline?, sensitivity: Sensitivity): MetricAssessment {
        if (value == null) {
            return MetricAssessment(metric, null, baseline, MetricStatus.NO_DATA, null, null, null)
        }
        if (baseline == null) {
            return MetricAssessment(metric, value, null, MetricStatus.CALIBRATING, null, null, null)
        }
        val delta: Double = value - baseline.median
        val z: Double = delta / baseline.scale
        val orientation: Double = when (metric.concern) {
            Concern.INCREASE -> 1.0
            Concern.DECREASE -> -1.0
            Concern.NONE -> 0.0
        }
        val concernZ: Double = z * orientation
        val concernDelta: Double = delta * orientation
        val limits: MetricThresholds = thresholds(metric)
        val shift: Double = sensitivity.zShift
        val status: MetricStatus = when {
            metric.concern == Concern.NONE -> MetricStatus.USUAL
            concernZ >= limits.unusualZ + shift && concernDelta >= limits.unusualAbsolute -> MetricStatus.UNUSUAL
            concernZ >= limits.watchZ + shift && concernDelta >= limits.watchAbsolute -> MetricStatus.WATCH
            else -> MetricStatus.USUAL
        }
        return MetricAssessment(metric, value, baseline, status, delta, z, concernZ)
    }
}
