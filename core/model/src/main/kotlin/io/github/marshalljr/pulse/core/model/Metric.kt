package io.github.marshalljr.pulse.core.model

/** Sens dans lequel un écart à la base est préoccupant. */
enum class Concern {
    /** Une hausse est préoccupante (FC au repos, stress, respiration). */
    INCREASE,

    /** Une baisse est préoccupante (SpO2, recharge, sommeil). */
    DECREASE,

    /** Indicateur d'activité : informatif, jamais un signal. */
    NONE,
}

/** Grande famille d'un indicateur, utilisée pour la détection des signaux. */
enum class MetricFamily {
    /** Mesure physiologique nocturne : peut contribuer à un signal. */
    PHYSIOLOGICAL,

    /** Reflète surtout l'emploi du temps (sommeil, activité) : jamais un signal seul. */
    BEHAVIOURAL,
}

/**
 * Indicateurs suivis par Pulse.
 *
 * Les indicateurs nocturnes sont rattachés à la date du réveil (convention Garmin).
 */
enum class Metric(
    val label: String,
    val unit: String,
    val concern: Concern,
    val family: MetricFamily,
    val decimals: Int,
) {
    RESTING_HR("FC au repos", "bpm", Concern.INCREASE, MetricFamily.PHYSIOLOGICAL, 0),
    SLEEP_DURATION("Sommeil", "min", Concern.DECREASE, MetricFamily.BEHAVIOURAL, 0),
    SLEEP_QUALITY("Sommeil profond + paradoxal", "%", Concern.DECREASE, MetricFamily.BEHAVIOURAL, 0),
    BODY_BATTERY_CHARGE("Recharge Body Battery", "pts", Concern.DECREASE, MetricFamily.PHYSIOLOGICAL, 0),
    NIGHT_STRESS("Stress nocturne", "/100", Concern.INCREASE, MetricFamily.PHYSIOLOGICAL, 0),
    NIGHT_RESPIRATION("Respiration", "/min", Concern.INCREASE, MetricFamily.PHYSIOLOGICAL, 1),
    NIGHT_SPO2("SpO₂ nocturne", "%", Concern.DECREASE, MetricFamily.PHYSIOLOGICAL, 0),
    NIGHT_HRV("VFC nocturne", "ms", Concern.DECREASE, MetricFamily.PHYSIOLOGICAL, 0),
    STEPS("Pas", "pas", Concern.NONE, MetricFamily.BEHAVIOURAL, 0),
    INTENSITY_MINUTES("Minutes d'intensité", "min", Concern.NONE, MetricFamily.BEHAVIOURAL, 0),
    DAY_STRESS("Stress de la journée", "/100", Concern.NONE, MetricFamily.BEHAVIOURAL, 0),
    BODY_BATTERY_HIGH("Body Battery au réveil", "/100", Concern.NONE, MetricFamily.BEHAVIOURAL, 0),
    BODY_BATTERY_LOW("Body Battery au plus bas", "/100", Concern.NONE, MetricFamily.BEHAVIOURAL, 0),
    ;

    val isNightly: Boolean
        get() = this in NIGHTLY

    companion object {
        val NIGHTLY: Set<Metric> = setOf(
            RESTING_HR, SLEEP_DURATION, SLEEP_QUALITY, BODY_BATTERY_CHARGE,
            NIGHT_STRESS, NIGHT_RESPIRATION, NIGHT_SPO2, NIGHT_HRV,
        )

        /** Indicateurs affichés en cartes sur l'écran Aujourd'hui, dans cet ordre. */
        val TODAY_CARDS: List<Metric> = listOf(
            SLEEP_DURATION, RESTING_HR, BODY_BATTERY_CHARGE, NIGHT_STRESS, NIGHT_SPO2, NIGHT_RESPIRATION,
        )

        fun fromKey(key: String): Metric? = entries.firstOrNull { it.name == key }
    }
}
