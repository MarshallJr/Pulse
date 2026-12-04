package io.github.marshalljr.pulse.core.analytics

import kotlin.math.abs

/** Statistiques robustes : peu sensibles aux nuits extrêmes, contrairement à la moyenne et à l'écart-type. */
object RobustStats {
    /** Facteur qui rend le MAD comparable à un écart-type pour une loi normale. */
    const val MAD_TO_SIGMA: Double = 1.4826

    fun median(values: Collection<Double>): Double {
        require(values.isNotEmpty()) { "La médiane d'une série vide n'existe pas" }
        val sorted: List<Double> = values.sorted()
        val middle: Int = sorted.size / 2
        return if (sorted.size % 2 == 0) (sorted[middle - 1] + sorted[middle]) / 2.0 else sorted[middle]
    }

    /** Écart absolu médian (Median Absolute Deviation). */
    fun mad(values: Collection<Double>): Double {
        val center: Double = median(values)
        return median(values.map { abs(it - center) })
    }
}
