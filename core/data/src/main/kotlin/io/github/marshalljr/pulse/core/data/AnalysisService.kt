package io.github.marshalljr.pulse.core.data

import io.github.marshalljr.pulse.core.analytics.DailyAnalysis
import io.github.marshalljr.pulse.core.analytics.DailyAnalysisEngine
import io.github.marshalljr.pulse.core.model.JournalEntry
import io.github.marshalljr.pulse.core.model.JournalType
import io.github.marshalljr.pulse.core.model.MetricHistory
import io.github.marshalljr.pulse.core.model.Signal
import io.github.marshalljr.pulse.core.model.UserSettings
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

/** Point d'entrée unique vers le moteur d'analyse, avec les règles d'exclusion de la base. */
@Singleton
class AnalysisService @Inject constructor(
    private val clock: Clock,
) {
    private val engine = DailyAnalysisEngine()

    val zone: ZoneId get() = clock.zone

    fun today(): LocalDate = LocalDate.now(clock)

    fun analyze(
        date: LocalDate,
        history: MetricHistory,
        settings: UserSettings,
        signals: List<Signal>,
        journal: List<JournalEntry>,
    ): DailyAnalysis = engine.analyze(
        date = date,
        history = history,
        sensitivity = settings.sensitivity,
        sleepNeedMinutes = settings.sleepNeedMinutes,
        windowDays = settings.baselineWindowDays,
        excludedDates = excludedDates(signals, journal),
    )

    /**
     * Nuits exclues de la base : celles couvertes par un signal (une semaine malade ne doit pas décaler
     * la référence) et la nuit qui suit une entrée « patraque ».
     */
    fun excludedDates(signals: List<Signal>, journal: List<JournalEntry>): Set<LocalDate> {
        val excluded: MutableSet<LocalDate> = mutableSetOf()
        for (signal in signals) {
            val start: LocalDate = signal.reasons.minOfOrNull { it.date } ?: signal.openedOn
            val end: LocalDate = signal.closedOn ?: signal.lastSeenOn
            var day: LocalDate = start
            while (!day.isAfter(end)) {
                excluded.add(day)
                day = day.plusDays(1)
            }
        }
        for (entry in journal.filter { it.type == JournalType.FEELING_UNWELL }) {
            val day: LocalDate = entry.at.atZone(zone).toLocalDate()
            excluded.add(day)
            excluded.add(day.plusDays(1))
        }
        return excluded
    }
}
