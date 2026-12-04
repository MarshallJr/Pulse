package io.github.marshalljr.pulse.core.model

import java.time.LocalDate
import java.util.SortedMap
import java.util.TreeMap

/** Historique immuable des valeurs par indicateur et par date. */
class MetricHistory private constructor(
    private val series: Map<Metric, SortedMap<LocalDate, Double>>,
) {
    fun value(metric: Metric, date: LocalDate): Double? = series[metric]?.get(date)

    fun valuesOn(date: LocalDate): Map<Metric, Double> =
        series.mapNotNull { (metric, values) -> values[date]?.let { metric to it } }.toMap()

    /** Valeurs strictement antérieures à [date], dans la fenêtre de [windowDays] jours précédents. */
    fun window(metric: Metric, date: LocalDate, windowDays: Int): Map<LocalDate, Double> {
        val values = series[metric] ?: return emptyMap()
        return values.subMap(date.minusDays(windowDays.toLong()), date)
    }

    fun series(metric: Metric, from: LocalDate, toInclusive: LocalDate): Map<LocalDate, Double> {
        val values = series[metric] ?: return emptyMap()
        return values.subMap(from, toInclusive.plusDays(1))
    }

    fun dates(): Set<LocalDate> = series.values.flatMapTo(sortedSetOf()) { it.keys }

    companion object {
        val EMPTY: MetricHistory = MetricHistory(emptyMap())

        fun of(values: Iterable<MetricValue>): MetricHistory {
            val grouped: MutableMap<Metric, SortedMap<LocalDate, Double>> = mutableMapOf()
            for (item in values) {
                grouped.getOrPut(item.metric) { TreeMap() }[item.date] = item.value
            }
            return MetricHistory(grouped)
        }
    }
}
