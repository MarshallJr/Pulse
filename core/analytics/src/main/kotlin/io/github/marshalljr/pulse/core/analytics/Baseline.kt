package io.github.marshalljr.pulse.core.analytics

import io.github.marshalljr.pulse.core.model.Metric
import io.github.marshalljr.pulse.core.model.MetricHistory
import java.time.LocalDate
import kotlin.math.max

/** Ligne de base personnelle d'un indicateur à une date donnée (calculée sans cette date). */
data class Baseline(
    val metric: Metric,
    val median: Double,
    /** Dispersion robuste : max(1,4826 × MAD, plancher de l'indicateur). */
    val scale: Double,
    val sampleSize: Int,
    val windowDays: Int,
) {
    /** Plage habituelle affichée : médiane ± [BAND_WIDTH] dispersions. */
    val usualLow: Double get() = median - BAND_WIDTH * scale
    val usualHigh: Double get() = median + BAND_WIDTH * scale

    /** Moins de [FULL_SAMPLE] nuits : résultats marqués provisoires. */
    val isProvisional: Boolean get() = sampleSize < FULL_SAMPLE

    companion object {
        const val BAND_WIDTH: Double = 1.5
        const val MIN_SAMPLE: Int = 7
        const val FULL_SAMPLE: Int = 14
    }
}

class BaselineCalculator(
    private val thresholds: (Metric) -> MetricThresholds = MetricThresholds::forMetric,
) {
    /**
     * Calcule la base de [metric] pour [date] à partir des [windowDays] jours précédents,
     * hors [excludedDates] (nuits d'un signal ouvert, nuits notées « patraque »).
     * Renvoie null s'il y a moins de [Baseline.MIN_SAMPLE] valeurs.
     */
    fun compute(
        history: MetricHistory,
        metric: Metric,
        date: LocalDate,
        windowDays: Int,
        excludedDates: Set<LocalDate> = emptySet(),
    ): Baseline? {
        val values: List<Double> = history.window(metric, date, windowDays)
            .filterKeys { it !in excludedDates }
            .values
            .toList()
        if (values.size < Baseline.MIN_SAMPLE) return null
        val median: Double = RobustStats.median(values)
        val robustSigma: Double = RobustStats.MAD_TO_SIGMA * RobustStats.mad(values)
        return Baseline(
            metric = metric,
            median = median,
            scale = max(robustSigma, thresholds(metric).sigmaFloor),
            sampleSize = values.size,
            windowDays = windowDays,
        )
    }

    /** Nombre de valeurs disponibles pour la base, même sous le minimum (pour l'état « Calibration »). */
    fun availableSamples(
        history: MetricHistory,
        metric: Metric,
        date: LocalDate,
        windowDays: Int,
        excludedDates: Set<LocalDate> = emptySet(),
    ): Int = history.window(metric, date, windowDays).keys.count { it !in excludedDates }
}
