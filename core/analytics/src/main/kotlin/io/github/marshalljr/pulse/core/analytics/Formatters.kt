package io.github.marshalljr.pulse.core.analytics

import io.github.marshalljr.pulse.core.model.Metric
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/** Mise en forme française : virgule décimale, espace insécable fine pour les milliers, durées « 7 h 18 ». */
object Formatters {
    private val symbols: DecimalFormatSymbols = DecimalFormatSymbols(Locale.FRANCE)
    private const val MINUS: String = "−"

    fun number(value: Double, decimals: Int): String {
        val pattern: String = if (decimals <= 0) "#,##0" else "#,##0." + "0".repeat(decimals)
        return DecimalFormat(pattern, symbols).format(value).replace('-', MINUS.single())
    }

    /** « 7 h 18 » à partir d'un nombre de minutes. */
    fun duration(minutes: Double): String {
        val total: Int = minutes.roundToInt()
        val hours: Int = total / 60
        val rest: Int = abs(total % 60)
        return if (hours == 0) "$rest min" else "$hours h ${rest.toString().padStart(2, '0')}"
    }

    /** Heure de coucher stockée en minutes après midi → « 23:04 ». */
    fun bedtime(minutesAfterNoon: Double): String {
        val total: Int = (minutesAfterNoon.roundToInt() + 12 * 60) % (24 * 60)
        return "%02d:%02d".format(total / 60, total % 60)
    }

    private val DURATIONS: Set<Metric> = setOf(
        Metric.SLEEP_DURATION, Metric.SLEEP_DEEP, Metric.SLEEP_LIGHT, Metric.SLEEP_REM, Metric.SLEEP_AWAKE,
    )

    /** Valeur sans unité (l'interface affiche l'unité à part). */
    fun value(metric: Metric, value: Double): String = when (metric) {
        in DURATIONS -> duration(value)
        Metric.BEDTIME -> bedtime(value)
        else -> number(value, metric.decimals)
    }

    fun valueWithUnit(metric: Metric, value: Double): String = when (metric) {
        in DURATIONS -> duration(value)
        Metric.BEDTIME -> bedtime(value)
        Metric.NIGHT_SPO2, Metric.SLEEP_QUALITY -> "${number(value, metric.decimals)} %"
        Metric.NIGHT_STRESS, Metric.DAY_STRESS, Metric.BODY_BATTERY_HIGH, Metric.BODY_BATTERY_LOW, Metric.SLEEP_SCORE ->
            "${number(value, metric.decimals)} / 100"
        else -> "${number(value, metric.decimals)} ${metric.unit}"
    }

    /** Écart signé : « +6 bpm », « −22 min ». */
    fun delta(metric: Metric, delta: Double): String {
        val sign: String = if (delta >= 0) "+" else MINUS
        val magnitude: Double = abs(delta)
        val body: String = when (metric) {
            in DURATIONS, Metric.BEDTIME -> if (magnitude >= 60) duration(magnitude) else "${magnitude.roundToInt()} min"
            Metric.NIGHT_SPO2, Metric.SLEEP_QUALITY -> "${number(magnitude, metric.decimals)} pt" + if (magnitude >= 2) "s" else ""
            Metric.NIGHT_STRESS, Metric.DAY_STRESS, Metric.BODY_BATTERY_CHARGE,
            Metric.BODY_BATTERY_HIGH, Metric.BODY_BATTERY_LOW, Metric.SLEEP_SCORE -> "${number(magnitude, 0)} pts"
            else -> "${number(magnitude, metric.decimals)} ${metric.unit}"
        }
        return sign + body
    }
}
