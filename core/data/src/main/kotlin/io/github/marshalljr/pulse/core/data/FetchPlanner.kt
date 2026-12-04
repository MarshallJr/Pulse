package io.github.marshalljr.pulse.core.data

import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** Importance d'une requête : l'essentiel passe d'abord, le reste seulement s'il reste des appels. */
enum class FetchPriority(
    /** Appels à garder en réserve après cette requête. */
    val reserve: Int,
) {
    ESSENTIAL(reserve = 0),
    USEFUL(reserve = 8),
    OPTIONAL(reserve = 16),
}

/** Endpoints Garmin utilisés par la synchro, du plus important au plus accessoire. */
enum class GarminEndpoint(val key: String, val priority: FetchPriority, val ranged: Boolean) {
    /** Sommeil de plusieurs nuits en un appel : durée, phases, souvent SpO2, respiration, stress, FC. */
    SLEEP("sleepSummaries", FetchPriority.ESSENTIAL, ranged = true),

    /** Pas, minutes d'intensité, stress du jour, FC au repos, Body Battery haut/bas. */
    DAILY_SUMMARIES("dailySummaries", FetchPriority.ESSENTIAL, ranged = true),
    HRV("hrvSummaries", FetchPriority.USEFUL, ranged = true),
    BODY_BATTERY("bodyBattery", FetchPriority.USEFUL, ranged = true),

    /** Détail complet d'une seule nuit, seulement si les résumés n'ont pas tout fourni. */
    SLEEP_DETAIL("dailySleep", FetchPriority.OPTIONAL, ranged = false),
    ;

    companion object {
        fun fromKey(key: String): GarminEndpoint? = entries.firstOrNull { it.key == key }
    }
}

data class FetchTask(val endpoint: GarminEndpoint, val start: LocalDate, val end: LocalDate) {
    val priority: FetchPriority get() = endpoint.priority
    val dates: List<LocalDate> get() = generateSequence(start) { it.plusDays(1) }.takeWhile { !it.isAfter(end) }.toList()
}

/**
 * Décide quoi demander à Garmin, sans jamais redemander une journée déjà stable.
 *
 * Une date est « stable » pour un endpoint quand elle a été récupérée après midi le lendemain :
 * Garmin ne la corrigera plus. Les dates récentes sont rafraîchies avec un intervalle minimal.
 */
object FetchPlanner {
    const val WINDOW_DAYS: Int = 42
    const val MAX_RANGE_DAYS: Int = 28
    const val MAX_TASKS_PER_SYNC: Int = 8
    const val MAX_DETAIL_PER_SYNC: Int = 3

    data class Input(
        val today: LocalDate,
        val now: LocalDateTime,
        /** Heure locale de la dernière récupération réussie, par endpoint et par date. */
        val fetchLog: Map<GarminEndpoint, Map<LocalDate, LocalDateTime>>,
        /** Nuits pour lesquelles la durée de sommeil est connue. */
        val nightDates: Set<LocalDate>,
        /** Nuits connues mais incomplètes (SpO2, respiration, stress, FC ou recharge manquants). */
        val incompleteNights: Set<LocalDate>,
        /** Rafraîchissement demandé par l'utilisateur : intervalles raccourcis, budget inchangé. */
        val force: Boolean = false,
    )

    fun plan(input: Input): List<FetchTask> {
        val window: List<LocalDate> = (WINDOW_DAYS - 1 downTo 0).map { input.today.minusDays(it.toLong()) }
        val ranged: List<FetchTask> = GarminEndpoint.entries.filter { it.ranged }.flatMap { endpoint ->
            val due: List<LocalDate> = window.filter { date -> isDue(endpoint, date, input) }
            chunks(due).map { (start, end) -> FetchTask(endpoint, start, end) }
        }
        val details: List<FetchTask> = input.incompleteNights
            .filter { !it.isBefore(window.first()) && !it.isAfter(input.today) }
            .filter { date -> isDue(GarminEndpoint.SLEEP_DETAIL, date, input) }
            .sortedDescending()
            .take(MAX_DETAIL_PER_SYNC)
            .map { FetchTask(GarminEndpoint.SLEEP_DETAIL, it, it) }

        return (ranged + details)
            .sortedWith(compareBy<FetchTask> { it.priority.ordinal }.thenByDescending { it.end })
            .take(MAX_TASKS_PER_SYNC)
    }

    internal fun isDue(endpoint: GarminEndpoint, date: LocalDate, input: Input): Boolean {
        val fetchedAt: LocalDateTime = input.fetchLog[endpoint]?.get(date) ?: return isWorthFirstFetch(endpoint, date, input)
        if (isSettled(date, fetchedAt)) return false
        val interval: Duration = if (input.force && endpoint != GarminEndpoint.SLEEP_DETAIL) FORCED_INTERVAL else interval(endpoint, date, input)
        return Duration.between(fetchedAt, input.now) >= interval
    }

    /** La VFC d'aujourd'hui n'existe qu'une fois la nuit synchronisée : inutile de la demander avant. */
    private fun isWorthFirstFetch(endpoint: GarminEndpoint, date: LocalDate, input: Input): Boolean =
        !(endpoint == GarminEndpoint.HRV && date == input.today && date !in input.nightDates)

    fun isSettled(date: LocalDate, fetchedAt: LocalDateTime): Boolean =
        !fetchedAt.isBefore(date.plusDays(1).atTime(SETTLED_AFTER))

    private fun interval(endpoint: GarminEndpoint, date: LocalDate, input: Input): Duration {
        val isToday: Boolean = date == input.today
        val nightKnown: Boolean = date in input.nightDates
        val morning: Boolean = input.now.toLocalTime().let { !it.isBefore(MORNING_START) && it.isBefore(MORNING_END) }
        return when (endpoint) {
            GarminEndpoint.SLEEP -> when {
                isToday && !nightKnown && morning -> Duration.ofMinutes(45)
                isToday && nightKnown -> Duration.ofHours(6)
                else -> Duration.ofHours(4)
            }
            GarminEndpoint.DAILY_SUMMARIES, GarminEndpoint.BODY_BATTERY -> if (isToday) Duration.ofHours(3) else Duration.ofHours(4)
            GarminEndpoint.HRV -> if (isToday && !nightKnown) FOREVER else Duration.ofHours(6)
            GarminEndpoint.SLEEP_DETAIL -> if (isToday || date == input.today.minusDays(1)) Duration.ofHours(6) else FOREVER
        }
    }

    /** Regroupe des dates triées en plages contiguës d'au plus [MAX_RANGE_DAYS] jours. */
    internal fun chunks(dates: List<LocalDate>): List<Pair<LocalDate, LocalDate>> {
        val result: MutableList<Pair<LocalDate, LocalDate>> = mutableListOf()
        var start: LocalDate? = null
        var end: LocalDate? = null
        for (date in dates.sorted()) {
            val currentStart: LocalDate? = start
            val currentEnd: LocalDate? = end
            if (currentStart == null || currentEnd == null) {
                start = date
                end = date
            } else if (date == currentEnd.plusDays(1) && currentStart.plusDays((MAX_RANGE_DAYS - 1).toLong()) >= date) {
                end = date
            } else {
                result.add(currentStart to currentEnd)
                start = date
                end = date
            }
        }
        val lastStart: LocalDate? = start
        val lastEnd: LocalDate? = end
        if (lastStart != null && lastEnd != null) result.add(lastStart to lastEnd)
        return result
    }

    private val SETTLED_AFTER: LocalTime = LocalTime.NOON
    private val MORNING_START: LocalTime = LocalTime.of(5, 0)
    private val MORNING_END: LocalTime = LocalTime.of(12, 0)
    private val FORCED_INTERVAL: Duration = Duration.ofMinutes(15)
    private val FOREVER: Duration = Duration.ofDays(3650)
}
