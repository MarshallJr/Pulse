package io.github.marshalljr.pulse.core.data

import io.github.marshalljr.pulse.core.analytics.Baseline
import io.github.marshalljr.pulse.core.analytics.BaselineCalculator
import io.github.marshalljr.pulse.core.analytics.DailyAnalysis
import io.github.marshalljr.pulse.core.analytics.MetricAssessment
import io.github.marshalljr.pulse.core.analytics.RecoveryScore
import io.github.marshalljr.pulse.core.analytics.SleepDebt
import io.github.marshalljr.pulse.core.database.DailyMetricDao
import io.github.marshalljr.pulse.core.database.JournalDao
import io.github.marshalljr.pulse.core.database.SignalDao
import io.github.marshalljr.pulse.core.database.SyncStateDao
import io.github.marshalljr.pulse.core.datastore.SettingsStore
import io.github.marshalljr.pulse.core.model.JournalEntry
import io.github.marshalljr.pulse.core.model.Metric
import io.github.marshalljr.pulse.core.model.MetricHistory
import io.github.marshalljr.pulse.core.model.Signal
import io.github.marshalljr.pulse.core.model.SyncStatus
import io.github.marshalljr.pulse.core.model.UserSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import java.time.Clock
import java.time.DayOfWeek
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/** Ce qu'affichent les écrans Aujourd'hui et Détails de la nuit pour une date. */
data class DayOverview(
    val date: LocalDate,
    val isToday: Boolean,
    val analysis: DailyAnalysis,
    /** Score de la veille, pour afficher l'évolution. */
    val previousScore: Int?,
    val openSignal: Signal?,
    val steps: Double?,
    val intensityMinutes: Double?,
    val dayStress: Double?,
    val bodyBatteryHigh: Double?,
    val bodyBatteryLow: Double?,
    val sleepDebt: SleepDebt.Result,
    val journal: List<JournalEntry>,
    val sync: SyncStatus,
    val settings: UserSettings,
) {
    val hasNight: Boolean get() = analysis.hasNightData
    val hasDayData: Boolean get() = listOf(steps, intensityMinutes, dayStress, bodyBatteryHigh).any { it != null }

    /** Valeur brute d'un indicateur (y compris les phases de sommeil, informatives). */
    fun value(metric: Metric): Double? = analysis.assessments[metric]?.value
}

/** Point de série pour le graphique de détail. */
data class MetricPoint(val date: LocalDate, val value: Double, val outsideBand: Boolean)

data class MetricDetail(
    val metric: Metric,
    val points: List<MetricPoint>,
    val baseline: Baseline?,
    val today: MetricAssessment,
    val windowDays: Int,
)

/** Une série de l'écran Tendances : valeurs, base personnelle et écart de la période à la base. */
data class TrendSeries(
    /** null pour le score de récupération, qui n'est pas un indicateur brut. */
    val metric: Metric?,
    val points: List<MetricPoint>,
    val latest: MetricPoint?,
    val baseline: Baseline?,
    /** Moyenne de la période − médiane de la base. */
    val periodDelta: Double?,
)

data class TrendsData(
    val days: Int,
    val from: LocalDate,
    val to: LocalDate,
    val score: TrendSeries,
    val series: List<TrendSeries>,
    val week: WeekTrends,
)

data class WeekTrends(
    val days: List<LocalDate>,
    val today: LocalDate,
    val steps: Map<LocalDate, Double>,
    val stepsAverage: Double?,
    val intensityTotal: Double,
    val sleepDebt: SleepDebt.Result,
    val sleepNeedMinutes: Int,
) {
    companion object {
        /** Recommandation OMS : 150 minutes d'activité modérée par semaine. */
        const val INTENSITY_GOAL_MINUTES: Int = 150
    }
}

/** Une ligne de l'écran Journal (une journée). */
data class DayListItem(
    val date: LocalDate,
    val score: Int?,
    val scoreLabel: String?,
    val sleepMinutes: Double?,
    val restingHr: Double?,
    val steps: Double?,
    val flaggedCount: Int,
    val journal: List<JournalEntry>,
)

@Singleton
class HealthRepository @Inject constructor(
    private val metricDao: DailyMetricDao,
    private val signalDao: SignalDao,
    private val journalDao: JournalDao,
    private val syncStateDao: SyncStateDao,
    private val settingsStore: SettingsStore,
    private val analysisService: AnalysisService,
    private val clock: Clock,
) {
    private val baselineCalculator = BaselineCalculator()

    private data class Snapshot(
        val history: MetricHistory,
        val signals: List<Signal>,
        val journal: List<JournalEntry>,
        val settings: UserSettings,
        val sync: SyncStatus,
    )

    private val history: Flow<MetricHistory> = metricDao.observeAll().map(EntityMappers::history)
    private val signals: Flow<List<Signal>> = signalDao.observeAll().map { list -> list.map(EntityMappers::signal) }
    private val journal: Flow<List<JournalEntry>> = journalDao.observeAll().map { list -> list.map(EntityMappers::journal) }

    private val snapshot: Flow<Snapshot> = combine(
        history,
        signals,
        journal,
        settingsStore.settings,
        combine(syncStateDao.observe(SyncRepository.SYNC_KEY), settingsStore.apiUsage) { state, usage -> state to usage },
    ) { history, signals, journal, settings, (state, usage) ->
        val today: LocalDate = analysisService.today()
        Snapshot(history, signals, journal, settings, EntityMappers.syncStatus(state, latestNight(history), usage, today, clock.instant()))
    }

    fun observeOverview(): Flow<DayOverview> = observeDay(null)

    /** [date] null : aujourd'hui, réévalué à chaque émission. */
    fun observeDay(date: LocalDate?): Flow<DayOverview> = snapshot.map { snap ->
        val today: LocalDate = analysisService.today()
        val day: LocalDate = date ?: today
        val analysis: DailyAnalysis = analyze(day, snap)
        val previous: DailyAnalysis = analyze(day.minusDays(1), snap)
        val dayValues: Map<Metric, Double> = snap.history.valuesOn(day)
        DayOverview(
            date = day,
            isToday = day == today,
            analysis = analysis,
            previousScore = (previous.score as? RecoveryScore.Available)?.value,
            openSignal = snap.signals.firstOrNull { it.isOpen },
            steps = dayValues[Metric.STEPS],
            intensityMinutes = dayValues[Metric.INTENSITY_MINUTES],
            dayStress = dayValues[Metric.DAY_STRESS],
            bodyBatteryHigh = dayValues[Metric.BODY_BATTERY_HIGH],
            bodyBatteryLow = dayValues[Metric.BODY_BATTERY_LOW],
            sleepDebt = SleepDebt.compute(snap.history, day, snap.settings.sleepNeedMinutes),
            journal = snap.journal.filter { it.at.atZone(analysisService.zone).toLocalDate() == day }.sortedBy { it.at },
            sync = snap.sync,
            settings = snap.settings,
        )
    }.flowOn(Dispatchers.Default)

    suspend fun currentOverview(): DayOverview = observeOverview().first()

    fun observeMetric(metric: Metric, days: Int): Flow<MetricDetail> = snapshot.map { snap ->
        val today: LocalDate = analysisService.today()
        val analysis: DailyAnalysis = analyze(today, snap)
        val baseline: Baseline? = baselineOf(metric, today, snap)
        MetricDetail(metric, points(metric, today, days, snap, baseline), baseline, analysis.assessments.getValue(metric), snap.settings.baselineWindowDays)
    }.flowOn(Dispatchers.Default)

    fun observeTrends(days: Int): Flow<TrendsData> = snapshot.map { snap ->
        val today: LocalDate = analysisService.today()
        val from: LocalDate = today.minusDays((days - 1).toLong())
        val scorePoints: List<MetricPoint> = generateSequence(from) { it.plusDays(1) }.takeWhile { !it.isAfter(today) }
            .mapNotNull { date ->
                (analyze(date, snap).score as? RecoveryScore.Available)?.let { MetricPoint(date, it.value.toDouble(), outsideBand = false) }
            }
            .toList()
        TrendsData(
            days = days,
            from = from,
            to = today,
            score = TrendSeries(null, scorePoints, scorePoints.lastOrNull(), null, null),
            series = TREND_METRICS.map { metric ->
                val baseline: Baseline? = baselineOf(metric, today, snap)
                val points: List<MetricPoint> = points(metric, today, days, snap, baseline)
                TrendSeries(
                    metric = metric,
                    points = points,
                    latest = points.lastOrNull(),
                    baseline = baseline,
                    periodDelta = if (baseline != null && points.isNotEmpty()) points.map { it.value }.average() - baseline.median else null,
                )
            },
            week = week(today, snap),
        )
    }.flowOn(Dispatchers.Default)

    /** Journées passées, de la plus récente à la plus ancienne, seulement celles qui ont des données. */
    fun observeDays(limit: Int = 60): Flow<List<DayListItem>> = snapshot.map { snap ->
        val today: LocalDate = analysisService.today()
        (0L until limit.toLong()).map { today.minusDays(it) }.mapNotNull { date ->
            val values: Map<Metric, Double> = snap.history.valuesOn(date)
            val entries: List<JournalEntry> = snap.journal.filter { it.at.atZone(analysisService.zone).toLocalDate() == date }
            if (values.isEmpty() && entries.isEmpty()) return@mapNotNull null
            val analysis: DailyAnalysis = analyze(date, snap)
            val score: RecoveryScore.Available? = analysis.score as? RecoveryScore.Available
            DayListItem(
                date = date,
                score = score?.value,
                scoreLabel = score?.label?.label,
                sleepMinutes = values[Metric.SLEEP_DURATION],
                restingHr = values[Metric.RESTING_HR],
                steps = values[Metric.STEPS],
                flaggedCount = analysis.flaggedPhysiological.size,
                journal = entries.sortedBy { it.at },
            )
        }
    }.flowOn(Dispatchers.Default)

    private fun analyze(date: LocalDate, snap: Snapshot): DailyAnalysis =
        analysisService.analyze(date, snap.history, snap.settings, snap.signals, snap.journal)

    private fun baselineOf(metric: Metric, date: LocalDate, snap: Snapshot): Baseline? =
        baselineCalculator.compute(snap.history, metric, date, snap.settings.baselineWindowDays, analysisService.excludedDates(snap.signals, snap.journal))

    private fun points(metric: Metric, today: LocalDate, days: Int, snap: Snapshot, baseline: Baseline?): List<MetricPoint> =
        snap.history.series(metric, today.minusDays((days - 1).toLong()), today).map { (date, value) ->
            MetricPoint(date, value, baseline != null && (value < baseline.usualLow || value > baseline.usualHigh))
        }

    private fun week(today: LocalDate, snap: Snapshot): WeekTrends {
        val monday: LocalDate = today.with(DayOfWeek.MONDAY)
        val steps: Map<LocalDate, Double> = snap.history.series(Metric.STEPS, monday, today)
        val intensity: Map<LocalDate, Double> = snap.history.series(Metric.INTENSITY_MINUTES, monday, today)
        // Moyenne des jours terminés uniquement : la journée en cours fausserait la moyenne.
        val completed: Collection<Double> = steps.filterKeys { it.isBefore(today) }.values
        return WeekTrends(
            days = (0L until 7L).map { monday.plusDays(it) },
            today = today,
            steps = steps,
            stepsAverage = completed.takeIf { it.isNotEmpty() }?.average(),
            intensityTotal = intensity.values.sum(),
            sleepDebt = SleepDebt.compute(snap.history, today, snap.settings.sleepNeedMinutes),
            sleepNeedMinutes = snap.settings.sleepNeedMinutes,
        )
    }

    private fun latestNight(history: MetricHistory): LocalDate? =
        history.dates().lastOrNull { date -> history.value(Metric.SLEEP_DURATION, date) != null || history.value(Metric.RESTING_HR, date) != null }

    companion object {
        val TREND_METRICS: List<Metric> = listOf(
            Metric.SLEEP_DURATION, Metric.SLEEP_QUALITY, Metric.RESTING_HR,
            Metric.BODY_BATTERY_CHARGE, Metric.NIGHT_STRESS, Metric.NIGHT_SPO2,
        )
    }
}
