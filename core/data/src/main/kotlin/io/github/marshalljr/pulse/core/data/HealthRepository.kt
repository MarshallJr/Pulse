package io.github.marshalljr.pulse.core.data

import io.github.marshalljr.pulse.core.analytics.Baseline
import io.github.marshalljr.pulse.core.analytics.BaselineCalculator
import io.github.marshalljr.pulse.core.analytics.DailyAnalysis
import io.github.marshalljr.pulse.core.analytics.MetricAssessment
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
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/** Ce qu'affiche l'écran Aujourd'hui. */
data class DayOverview(
    val date: LocalDate,
    val analysis: DailyAnalysis,
    val openSignal: Signal?,
    val steps: Double?,
    val intensityMinutes: Double?,
    val dayStress: Double?,
    val bodyBatteryHigh: Double?,
    val bodyBatteryLow: Double?,
    val sleepDebt: SleepDebt.Result,
    val sync: SyncStatus,
    val settings: UserSettings,
)

/** Point de série pour le graphique de détail. */
data class MetricPoint(val date: LocalDate, val value: Double, val outsideBand: Boolean)

data class MetricDetail(
    val metric: Metric,
    val points: List<MetricPoint>,
    val baseline: Baseline?,
    val today: MetricAssessment,
    val windowDays: Int,
)

data class WeekTrends(
    val days: List<LocalDate>,
    val today: LocalDate,
    val steps: Map<LocalDate, Double>,
    val stepsAverage: Double?,
    val intensityTotal: Double,
    val sleepDebt: SleepDebt.Result,
    val sleepNeedMinutes: Int,
    val restingHr: Map<LocalDate, Double>,
) {
    companion object {
        /** Recommandation OMS : 150 minutes d'activité modérée par semaine. */
        const val INTENSITY_GOAL_MINUTES: Int = 150
    }
}

@Singleton
class HealthRepository @Inject constructor(
    private val metricDao: DailyMetricDao,
    private val signalDao: SignalDao,
    private val journalDao: JournalDao,
    private val syncStateDao: SyncStateDao,
    private val settingsStore: SettingsStore,
    private val analysisService: AnalysisService,
) {
    private val baselineCalculator = BaselineCalculator()

    private val history: Flow<MetricHistory> = metricDao.observeAll().map(EntityMappers::history)
    private val signals: Flow<List<Signal>> = signalDao.observeAll().map { list -> list.map(EntityMappers::signal) }
    private val journal: Flow<List<JournalEntry>> = journalDao.observeAll().map { list -> list.map(EntityMappers::journal) }

    fun observeOverview(): Flow<DayOverview> = combine(
        history,
        signals,
        journal,
        settingsStore.settings,
        syncStateDao.observe(SyncRepository.SYNC_KEY),
    ) { history, signals, journal, settings, syncState ->
        val today: LocalDate = analysisService.today()
        val analysis: DailyAnalysis = analysisService.analyze(today, history, settings, signals, journal)
        val dayValues: Map<Metric, Double> = history.valuesOn(today)
        DayOverview(
            date = today,
            analysis = analysis,
            openSignal = signals.firstOrNull { it.isOpen },
            steps = dayValues[Metric.STEPS],
            intensityMinutes = dayValues[Metric.INTENSITY_MINUTES],
            dayStress = dayValues[Metric.DAY_STRESS],
            bodyBatteryHigh = dayValues[Metric.BODY_BATTERY_HIGH],
            bodyBatteryLow = dayValues[Metric.BODY_BATTERY_LOW],
            sleepDebt = SleepDebt.compute(history, today, settings.sleepNeedMinutes),
            sync = EntityMappers.syncStatus(syncState, latestNight(history)),
            settings = settings,
        )
    }.flowOn(Dispatchers.Default)

    suspend fun currentOverview(): DayOverview = observeOverview().first()

    fun observeMetric(metric: Metric, days: Int): Flow<MetricDetail> = combine(
        history,
        signals,
        journal,
        settingsStore.settings,
    ) { history, signals, journal, settings ->
        val today: LocalDate = analysisService.today()
        val analysis: DailyAnalysis = analysisService.analyze(today, history, settings, signals, journal)
        val excluded: Set<LocalDate> = analysisService.excludedDates(signals, journal)
        val baseline: Baseline? = baselineCalculator.compute(history, metric, today, settings.baselineWindowDays, excluded)
        val points: List<MetricPoint> = history.series(metric, today.minusDays((days - 1).toLong()), today).map { (date, value) ->
            MetricPoint(date, value, baseline != null && (value < baseline.usualLow || value > baseline.usualHigh))
        }
        MetricDetail(metric, points, baseline, analysis.assessments.getValue(metric), settings.baselineWindowDays)
    }.flowOn(Dispatchers.Default)

    /** Semaine en cours (lundi → dimanche) pour l'écran Tendances. */
    fun observeWeek(): Flow<WeekTrends> = combine(history, settingsStore.settings) { history, settings ->
        val today: LocalDate = analysisService.today()
        val monday: LocalDate = today.with(java.time.DayOfWeek.MONDAY)
        val days: List<LocalDate> = (0L until 7L).map { monday.plusDays(it) }
        val steps: Map<LocalDate, Double> = history.series(Metric.STEPS, monday, today)
        val intensity: Map<LocalDate, Double> = history.series(Metric.INTENSITY_MINUTES, monday, today)
        // Moyenne des jours terminés uniquement : la journée en cours fausserait la moyenne.
        val completedSteps: Collection<Double> = steps.filterKeys { it.isBefore(today) }.values
        WeekTrends(
            days = days,
            today = today,
            steps = steps,
            stepsAverage = completedSteps.takeIf { it.isNotEmpty() }?.average(),
            intensityTotal = intensity.values.sum(),
            sleepDebt = SleepDebt.compute(history, today, settings.sleepNeedMinutes),
            sleepNeedMinutes = settings.sleepNeedMinutes,
            restingHr = history.series(Metric.RESTING_HR, today.minusDays(6), today),
        )
    }.flowOn(Dispatchers.Default)

    private fun latestNight(history: MetricHistory): LocalDate? =
        history.dates().lastOrNull { date -> Metric.NIGHTLY.any { history.value(it, date) != null } }
}
