package io.github.marshalljr.pulse.core.designsystem

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DirectionsWalk
import androidx.compose.material.icons.outlined.Air
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.MonitorHeart
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material.icons.outlined.Timeline
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import io.github.marshalljr.pulse.core.analytics.Formatters
import io.github.marshalljr.pulse.core.analytics.MetricAssessment
import io.github.marshalljr.pulse.core.analytics.MetricStatus
import io.github.marshalljr.pulse.core.analytics.RecoveryLabel
import io.github.marshalljr.pulse.core.model.Concern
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

    /** Tonalité à afficher sur une tuile : seulement quand il y a quelque chose à signaler. */
    fun tileTone(assessment: MetricAssessment): StatusTone? = when (assessment.status) {
        MetricStatus.WATCH -> StatusTone.WATCH
        MetricStatus.UNUSUAL -> StatusTone.ALERT
        else -> null
    }

    fun statusLabel(assessment: MetricAssessment): String =
        if (assessment.isProvisional && assessment.status.isFlagged) "${assessment.status.label} (provisoire)" else assessment.status.label

    /** Valeur affichée en grand, sans l'unité. */
    fun value(assessment: MetricAssessment): String =
        assessment.value?.let { Formatters.value(assessment.metric, it) } ?: "—"

    fun valueOrNull(assessment: MetricAssessment?): String? =
        assessment?.value?.let { Formatters.value(assessment.metric, it) }

    fun unit(metric: Metric): String = when (metric) {
        Metric.SLEEP_DURATION, Metric.SLEEP_DEEP, Metric.SLEEP_LIGHT, Metric.SLEEP_REM, Metric.SLEEP_AWAKE, Metric.BEDTIME -> ""
        Metric.NIGHT_STRESS, Metric.DAY_STRESS, Metric.BODY_BATTERY_HIGH, Metric.BODY_BATTERY_LOW, Metric.SLEEP_SCORE -> "/100"
        Metric.BODY_BATTERY_CHARGE -> "pts"
        else -> metric.unit
    }

    /** Libellé court pour les tuiles. */
    fun shortLabel(metric: Metric): String = when (metric) {
        Metric.SLEEP_DURATION -> "Sommeil"
        Metric.RESTING_HR -> "FC au repos"
        Metric.BODY_BATTERY_CHARGE -> "Recharge"
        Metric.NIGHT_STRESS -> "Stress"
        Metric.NIGHT_SPO2 -> "SpO₂"
        Metric.NIGHT_RESPIRATION -> "Respiration"
        Metric.SLEEP_QUALITY -> "Profond + paradoxal"
        Metric.NIGHT_HRV -> "VFC"
        else -> metric.label
    }

    fun icon(metric: Metric): ImageVector = when (metric) {
        Metric.SLEEP_DURATION, Metric.SLEEP_DEEP, Metric.SLEEP_LIGHT, Metric.SLEEP_REM, Metric.SLEEP_AWAKE, Metric.BEDTIME -> Icons.Outlined.Bedtime
        Metric.SLEEP_QUALITY, Metric.SLEEP_SCORE -> Icons.Outlined.NightsStay
        Metric.RESTING_HR -> Icons.Outlined.MonitorHeart
        Metric.BODY_BATTERY_CHARGE, Metric.BODY_BATTERY_HIGH, Metric.BODY_BATTERY_LOW -> Icons.Outlined.BatteryChargingFull
        Metric.NIGHT_STRESS, Metric.DAY_STRESS -> Icons.Outlined.Bolt
        Metric.NIGHT_SPO2 -> Icons.Outlined.WaterDrop
        Metric.NIGHT_RESPIRATION -> Icons.Outlined.Air
        Metric.NIGHT_HRV -> Icons.Outlined.Timeline
        Metric.STEPS -> Icons.AutoMirrored.Outlined.DirectionsWalk
        Metric.INTENSITY_MINUTES -> Icons.Outlined.LocalFireDepartment
    }

    @Composable
    fun tint(metric: Metric): Color {
        val colors: PulseColors = PulseTheme.colors
        return when (metric) {
            Metric.SLEEP_DURATION, Metric.SLEEP_QUALITY, Metric.SLEEP_SCORE, Metric.SLEEP_DEEP, Metric.BEDTIME -> colors.violet
            Metric.SLEEP_LIGHT -> colors.blue
            Metric.SLEEP_REM -> colors.turquoise
            Metric.SLEEP_AWAKE -> colors.textMuted
            Metric.RESTING_HR -> colors.pink
            Metric.BODY_BATTERY_CHARGE, Metric.BODY_BATTERY_HIGH, Metric.BODY_BATTERY_LOW -> colors.turquoise
            Metric.NIGHT_STRESS, Metric.DAY_STRESS, Metric.INTENSITY_MINUTES -> colors.orange
            Metric.NIGHT_SPO2, Metric.NIGHT_HRV -> colors.blue
            Metric.NIGHT_RESPIRATION -> colors.turquoise
            Metric.STEPS -> colors.blue
        }
    }

    /** Une hausse est-elle favorable ? null pour les indicateurs neutres. */
    fun goodWhenUp(metric: Metric): Boolean? = when (metric.concern) {
        Concern.INCREASE -> false
        Concern.DECREASE -> true
        Concern.NONE -> null
    }

    fun deltaText(assessment: MetricAssessment): String {
        val delta: Double? = assessment.delta
        return when {
            assessment.value == null -> "Pas de mesure"
            delta == null -> "Base en cours de calcul"
            else -> "${Formatters.delta(assessment.metric, delta)} vs ta base"
        }
    }
}

/** Icône utilisée pour le score de récupération. */
val ScoreIcon: ImageVector get() = Icons.Outlined.AutoAwesome
