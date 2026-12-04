package io.github.marshalljr.pulse.core.analytics

import io.github.marshalljr.pulse.core.model.Metric
import io.github.marshalljr.pulse.core.model.MetricHistory
import java.time.LocalDate

/** Dette de sommeil mesurée contre un besoin fixe, pas contre la base : un manque chronique reste visible. */
object SleepDebt {
    data class Result(
        val debtMinutes: Double,
        val nightsCounted: Int,
        val perNightShortfall: Map<LocalDate, Double>,
    )

    fun compute(history: MetricHistory, lastNight: LocalDate, needMinutes: Int, nights: Int = 7): Result {
        val window: Map<LocalDate, Double> =
            history.series(Metric.SLEEP_DURATION, lastNight.minusDays((nights - 1).toLong()), lastNight)
        val shortfall: Map<LocalDate, Double> = window.mapValues { (_, minutes) -> (needMinutes - minutes).coerceAtLeast(0.0) }
        return Result(
            debtMinutes = shortfall.values.sum(),
            nightsCounted = window.size,
            perNightShortfall = shortfall,
        )
    }
}
