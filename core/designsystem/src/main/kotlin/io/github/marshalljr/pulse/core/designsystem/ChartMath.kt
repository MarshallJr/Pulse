package io.github.marshalljr.pulse.core.designsystem

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

/** Calculs purs des graphiques : graduations « rondes » et point le plus proche du doigt. */
object ChartMath {

    data class Scale(val min: Double, val max: Double, val ticks: List<Double>)

    /**
     * Échelle aux graduations lisibles (pas de 1, 2 ou 5 × 10ⁿ, jamais de demi-unité sur des valeurs entières) qui contient toutes les valeurs.
     * [targetTicks] est indicatif : on obtient en général 3 à 6 graduations.
     */
    fun niceScale(rawMin: Double, rawMax: Double, targetTicks: Int = 4): Scale {
        var low: Double = rawMin
        var high: Double = rawMax
        if (high - low < 1e-9) {
            val margin: Double = if (abs(low) < 1e-9) 1.0 else abs(low) * 0.05
            low -= margin
            high += margin
        }
        val step: Double = niceStep((high - low) / (targetTicks - 1).coerceAtLeast(1))
        val min: Double = floor(low / step) * step
        val max: Double = ceil(high / step) * step
        val ticks: List<Double> = generateSequence(min) { it + step }
            .takeWhile { it <= max + step / 1000 }
            .map { (it / step).let(Math::round) * step }
            .toList()
        return Scale(min, max, ticks)
    }

    fun niceStep(rough: Double): Double {
        if (rough <= 0) return 1.0
        val magnitude: Double = 10.0.pow(floor(log10(rough)))
        val fraction: Double = rough / magnitude
        val nice: Double = when {
            fraction <= 1.0 -> 1.0
            fraction <= 2.0 -> 2.0
            fraction <= 5.0 -> 5.0
            else -> 10.0
        }
        return nice * magnitude
    }

    /** Indice, dans [xs], de l'abscisse la plus proche de [x] ; null si la liste est vide. */
    fun nearestIndex(xs: List<Float>, x: Float): Int? =
        xs.indices.minByOrNull { abs(xs[it] - x) }
}
