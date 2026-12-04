package io.github.marshalljr.pulse.core.analytics

import io.github.marshalljr.pulse.core.model.Metric

/**
 * Seuils d'un indicateur. Un statut exige à la fois un écart statistique (z robuste)
 * ET un écart minimal en valeur absolue, pour qu'une base très régulière ne transforme
 * pas 2 bpm en alerte.
 *
 * Valeurs de départ, à recalibrer après 4 à 6 semaines de vraies données.
 */
data class MetricThresholds(
    val watchZ: Double,
    val watchAbsolute: Double,
    val unusualZ: Double,
    val unusualAbsolute: Double,
    /** Plancher de dispersion : évite qu'un MAD minuscule rende chaque petit écart énorme. */
    val sigmaFloor: Double,
) {
    companion object {
        private val INFORMATIONAL = MetricThresholds(
            watchZ = Double.POSITIVE_INFINITY,
            watchAbsolute = Double.POSITIVE_INFINITY,
            unusualZ = Double.POSITIVE_INFINITY,
            unusualAbsolute = Double.POSITIVE_INFINITY,
            sigmaFloor = 1.0,
        )

        val DEFAULTS: Map<Metric, MetricThresholds> = mapOf(
            Metric.RESTING_HR to MetricThresholds(1.5, 3.0, 2.5, 6.0, sigmaFloor = 1.5),
            Metric.NIGHT_RESPIRATION to MetricThresholds(1.5, 0.7, 2.5, 1.5, sigmaFloor = 0.3),
            Metric.NIGHT_STRESS to MetricThresholds(1.5, 6.0, 2.5, 12.0, sigmaFloor = 3.0),
            Metric.NIGHT_SPO2 to MetricThresholds(1.5, 1.5, 2.5, 3.0, sigmaFloor = 0.7),
            Metric.BODY_BATTERY_CHARGE to MetricThresholds(1.5, 10.0, 2.5, 20.0, sigmaFloor = 5.0),
            Metric.SLEEP_DURATION to MetricThresholds(1.5, 45.0, 2.5, 90.0, sigmaFloor = 20.0),
            Metric.SLEEP_QUALITY to MetricThresholds(1.5, 8.0, 2.5, 15.0, sigmaFloor = 4.0),
            Metric.NIGHT_HRV to MetricThresholds(1.5, 5.0, 2.5, 10.0, sigmaFloor = 3.0),
            Metric.STEPS to INFORMATIONAL.copy(sigmaFloor = 500.0),
            Metric.INTENSITY_MINUTES to INFORMATIONAL.copy(sigmaFloor = 5.0),
            Metric.DAY_STRESS to INFORMATIONAL.copy(sigmaFloor = 3.0),
            Metric.BODY_BATTERY_HIGH to INFORMATIONAL.copy(sigmaFloor = 5.0),
            Metric.BODY_BATTERY_LOW to INFORMATIONAL.copy(sigmaFloor = 5.0),
        )

        fun forMetric(metric: Metric): MetricThresholds = DEFAULTS[metric] ?: INFORMATIONAL
    }
}
