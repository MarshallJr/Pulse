package io.github.marshalljr.pulse.core.model

import java.time.Instant
import java.time.LocalDate

/** Résumé d'une nuit, rattaché à la date du réveil. Tous les champs sont optionnels : la montre peut ne pas les fournir. */
data class NightSummary(
    val date: LocalDate,
    val sleepSeconds: Int? = null,
    val deepSleepSeconds: Int? = null,
    val remSleepSeconds: Int? = null,
    val lightSleepSeconds: Int? = null,
    val awakeSeconds: Int? = null,
    val sleepStart: Instant? = null,
    val sleepEnd: Instant? = null,
    val restingHeartRate: Double? = null,
    val averageSpo2: Double? = null,
    val lowestSpo2: Double? = null,
    val averageRespiration: Double? = null,
    val averageSleepStress: Double? = null,
    val hrvNightAverage: Double? = null,
    val bodyBatteryCharge: Double? = null,
    val garminSleepScore: Double? = null,
) {
    /** Valeurs des indicateurs nocturnes, uniquement pour les champs présents. */
    fun metricValues(): Map<Metric, Double> = buildMap {
        sleepSeconds?.takeIf { it > 0 }?.let { total ->
            put(Metric.SLEEP_DURATION, total / 60.0)
            val deep = deepSleepSeconds
            val rem = remSleepSeconds
            if (deep != null && rem != null) {
                put(Metric.SLEEP_QUALITY, (deep + rem) * 100.0 / total)
            }
        }
        restingHeartRate?.takeIf { it > 0 }?.let { put(Metric.RESTING_HR, it) }
        averageSpo2?.takeIf { it > 0 }?.let { put(Metric.NIGHT_SPO2, it) }
        averageRespiration?.takeIf { it > 0 }?.let { put(Metric.NIGHT_RESPIRATION, it) }
        averageSleepStress?.takeIf { it >= 0 }?.let { put(Metric.NIGHT_STRESS, it) }
        hrvNightAverage?.takeIf { it > 0 }?.let { put(Metric.NIGHT_HRV, it) }
        bodyBatteryCharge?.let { put(Metric.BODY_BATTERY_CHARGE, it) }
    }
}

/** Résumé d'une journée calendaire. */
data class DaySummary(
    val date: LocalDate,
    val steps: Double? = null,
    val intensityMinutes: Double? = null,
    val averageStress: Double? = null,
    val bodyBatteryHigh: Double? = null,
    val bodyBatteryLow: Double? = null,
    val restingHeartRate: Double? = null,
) {
    fun metricValues(): Map<Metric, Double> = buildMap {
        steps?.let { put(Metric.STEPS, it) }
        intensityMinutes?.let { put(Metric.INTENSITY_MINUTES, it) }
        averageStress?.takeIf { it >= 0 }?.let { put(Metric.DAY_STRESS, it) }
        bodyBatteryHigh?.let { put(Metric.BODY_BATTERY_HIGH, it) }
        bodyBatteryLow?.let { put(Metric.BODY_BATTERY_LOW, it) }
    }
}

/** Valeur d'un indicateur pour une date donnée. */
data class MetricValue(
    val date: LocalDate,
    val metric: Metric,
    val value: Double,
)
