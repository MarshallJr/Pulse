package io.github.marshalljr.pulse.core.analytics

import io.github.marshalljr.pulse.core.model.Metric
import io.github.marshalljr.pulse.core.model.MetricHistory
import io.github.marshalljr.pulse.core.model.MetricValue
import java.time.LocalDate

/** Construit des historiques synthétiques dont la médiane et la dispersion robuste sont connues. */
object Fixtures {
    val TODAY: LocalDate = LocalDate.of(2026, 12, 4)

    /** Décalages cycliques : médiane 0, MAD 1 → dispersion robuste = 1,4826 × k. */
    private val OFFSETS: List<Double> = listOf(-2.0, -1.0, 0.0, 1.0, 2.0)

    data class Spec(val median: Double, val robustSigma: Double)

    /**
     * Prototype Pulse du 4 décembre : bases supposées et valeurs de la nuit
     * (FC +6, sommeil −22 min, recharge −4, stress +9, respiration +0,8).
     */
    val PROTOTYPE_SPECS: Map<Metric, Spec> = mapOf(
        Metric.RESTING_HR to Spec(56.0, 3.0),
        Metric.SLEEP_DURATION to Spec(460.0, 40.0),
        Metric.SLEEP_QUALITY to Spec(40.0, 5.0),
        Metric.BODY_BATTERY_CHARGE to Spec(48.0, 6.0),
        Metric.NIGHT_STRESS to Spec(22.0, 5.0),
        Metric.NIGHT_RESPIRATION to Spec(16.0, 0.6),
        Metric.NIGHT_SPO2 to Spec(97.0, 1.0),
    )

    val PROTOTYPE_NIGHT: Map<Metric, Double> = mapOf(
        Metric.RESTING_HR to 62.0,
        Metric.SLEEP_DURATION to 438.0,
        Metric.SLEEP_QUALITY to 40.0,
        Metric.BODY_BATTERY_CHARGE to 44.0,
        Metric.NIGHT_STRESS to 31.0,
        Metric.NIGHT_RESPIRATION to 16.8,
        Metric.NIGHT_SPO2 to 96.0,
    )

    /** [nights] nuits de base avant [until] (exclu), plus des nuits spécifiques. */
    fun history(
        specs: Map<Metric, Spec>,
        until: LocalDate,
        nights: Int = 28,
        overrides: Map<LocalDate, Map<Metric, Double>> = emptyMap(),
    ): MetricHistory {
        val values: MutableList<MetricValue> = mutableListOf()
        for (index in 1..nights) {
            val date: LocalDate = until.minusDays(index.toLong())
            if (date in overrides) continue
            for ((metric, spec) in specs) {
                val k: Double = spec.robustSigma / RobustStats.MAD_TO_SIGMA
                values.add(MetricValue(date, metric, spec.median + OFFSETS[index % OFFSETS.size] * k))
            }
        }
        for ((date, metrics) in overrides) {
            for ((metric, value) in metrics) values.add(MetricValue(date, metric, value))
        }
        return MetricHistory.of(values)
    }
}
