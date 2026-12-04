package io.github.marshalljr.pulse.core.designsystem

import io.github.marshalljr.pulse.core.analytics.Formatters
import io.github.marshalljr.pulse.core.analytics.MetricAssessment
import io.github.marshalljr.pulse.core.analytics.MetricStatus
import io.github.marshalljr.pulse.core.analytics.RecoveryLabel
import io.github.marshalljr.pulse.core.model.Metric

/** Correspondance entre statuts métier et éléments d'interface. */
object MetricUi {
    fun tone(status: MetricStatus): StatusTone = when (status) {
        MetricStatus.USUAL -> StatusTone.GOOD
        MetricStatus.WATCH -> StatusTone.WATCH
        MetricStatus.UNUSUAL -> StatusTone.ALERT
        MetricStatus.CALIBRATING -> StatusTone.PENDING
        MetricStatus.NO_DATA -> StatusTone.NEUTRAL
    }

    fun tone(label: RecoveryLabel): StatusTone = when (label) {
        RecoveryLabel.EXCELLENT, RecoveryLabel.CORRECT -> StatusTone.GOOD
        RecoveryLabel.REDUCED -> StatusTone.WATCH
        RecoveryLabel.LOW -> StatusTone.ALERT
    }

    fun statusLabel(assessment: MetricAssessment): String =
        if (assessment.isProvisional && assessment.status.isFlagged) "${assessment.status.label} (provisoire)" else assessment.status.label

    /** Valeur affichée en grand sur une carte, sans l'unité. */
    fun value(assessment: MetricAssessment): String =
        assessment.value?.let { Formatters.value(assessment.metric, it) } ?: "–"

    fun unit(metric: Metric): String = when (metric) {
        Metric.SLEEP_DURATION -> ""
        Metric.NIGHT_STRESS, Metric.DAY_STRESS, Metric.BODY_BATTERY_HIGH, Metric.BODY_BATTERY_LOW -> "/ 100"
        Metric.BODY_BATTERY_CHARGE -> "pts"
        else -> metric.unit
    }

    fun deltaText(assessment: MetricAssessment): String = when {
        assessment.value == null -> "Pas de mesure cette nuit"
        assessment.delta == null -> "Base en cours de calcul"
        else -> "${Formatters.delta(assessment.metric, assessment.delta!!)} vs ta base"
    }
}
