package io.github.marshalljr.pulse.core.data

import io.github.marshalljr.pulse.core.analytics.DailyAnalysis
import io.github.marshalljr.pulse.core.analytics.RecoveryScore
import io.github.marshalljr.pulse.core.analytics.SignalDecision
import io.github.marshalljr.pulse.core.analytics.SignalDetector
import io.github.marshalljr.pulse.core.database.DailyMetricDao
import io.github.marshalljr.pulse.core.database.FetchLogDao
import io.github.marshalljr.pulse.core.database.FetchLogEntity
import io.github.marshalljr.pulse.core.database.JournalDao
import io.github.marshalljr.pulse.core.database.RawPayloadDao
import io.github.marshalljr.pulse.core.database.RawPayloadEntity
import io.github.marshalljr.pulse.core.database.RecoveryScoreDao
import io.github.marshalljr.pulse.core.database.RecoveryScoreEntity
import io.github.marshalljr.pulse.core.database.SignalDao
import io.github.marshalljr.pulse.core.database.SyncStateDao
import io.github.marshalljr.pulse.core.database.SyncStateEntity
import io.github.marshalljr.pulse.core.datastore.SettingsStore
import io.github.marshalljr.pulse.core.model.DaySummary
import io.github.marshalljr.pulse.core.model.JournalEntry
import io.github.marshalljr.pulse.core.model.Metric
import io.github.marshalljr.pulse.core.model.MetricHistory
import io.github.marshalljr.pulse.core.model.MetricValue
import io.github.marshalljr.pulse.core.model.NightSummary
import io.github.marshalljr.pulse.core.model.Signal
import io.github.marshalljr.pulse.core.model.UserSettings
import io.github.marshalljr.pulse.data.garmin.GarminApiException
import io.github.marshalljr.pulse.data.garmin.GarminAuthException
import io.github.marshalljr.pulse.data.garmin.GarminMapper
import io.github.marshalljr.pulse.data.garmin.GarminPersonalApiClient
import io.github.marshalljr.pulse.data.garmin.GarminRateLimitException
import io.github.marshalljr.pulse.data.garmin.MissingApiKeyException
import io.github.marshalljr.pulse.data.garmin.RequestBlockedException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

sealed interface SyncOutcome {
    /** [openedSignal] : signal ouvert par cette synchro, à notifier éventuellement. */
    data class Success(val tasksDone: Int, val tasksSkipped: Int, val openedSignal: Signal?) : SyncOutcome

    /** Tout est déjà à jour : aucune requête envoyée. */
    data object UpToDate : SyncOutcome

    /** Limite Garmin (429) ou budget du jour atteint : rien avant [until]. Les données déjà reçues sont gardées. */
    data class Paused(val until: Instant?, val tasksDone: Int, val openedSignal: Signal?) : SyncOutcome
    data object NotConfigured : SyncOutcome
    data object NeedsReconnect : SyncOutcome
    data class Failure(val message: String, val retryable: Boolean) : SyncOutcome
}

/**
 * Synchronisation économe avec la Personal API.
 *
 * - [FetchPlanner] choisit les plages à demander ; une journée stable n'est jamais redemandée.
 * - [RequestBudget] compte chaque requête ; l'essentiel (sommeil, résumé du jour) passe d'abord,
 *   le reste seulement s'il reste des appels.
 * - Chaque réponse est enregistrée aussitôt : un 429 en cours de route ne fait rien perdre.
 */
@Singleton
class SyncRepository @Inject constructor(
    private val client: GarminPersonalApiClient,
    private val budget: RequestBudget,
    private val rawPayloadDao: RawPayloadDao,
    private val metricDao: DailyMetricDao,
    private val fetchLogDao: FetchLogDao,
    private val scoreDao: RecoveryScoreDao,
    private val signalDao: SignalDao,
    private val journalDao: JournalDao,
    private val syncStateDao: SyncStateDao,
    private val settingsStore: SettingsStore,
    private val analysisService: AnalysisService,
    private val clock: Clock,
) {
    private val mutex = Mutex()
    private val detector = SignalDetector()
    private val json: Json = GarminPersonalApiClient.DEFAULT_JSON

    suspend fun sync(force: Boolean = false): SyncOutcome = mutex.withLock {
        if (settingsStore.apiKey() == null) return@withLock SyncOutcome.NotConfigured
        remapIfNeeded()
        budget.blockedUntil()?.let { until -> return@withLock SyncOutcome.Paused(until, 0, null) }

        val zone: ZoneId = analysisService.zone
        val today: LocalDate = analysisService.today()
        val now: LocalDateTime = LocalDateTime.now(clock)
        val history: MetricHistory = EntityMappers.history(metricDao.all())
        val tasks: List<FetchTask> = FetchPlanner.plan(
            FetchPlanner.Input(
                today = today,
                now = now,
                fetchLog = loadFetchLog(today, zone),
                nightDates = nightDates(history),
                incompleteNights = incompleteNights(history),
                force = force,
            ),
        )
        if (tasks.isEmpty()) return@withLock SyncOutcome.UpToDate

        val nightsWithRhr: MutableSet<LocalDate> = history.dates().filterTo(mutableSetOf()) { history.value(Metric.RESTING_HR, it) != null }
        var done = 0
        var skipped = 0
        var earliest: LocalDate? = null
        var stop: SyncOutcome? = null
        for (task in tasks) {
            if (!budget.canSpend(task.priority)) {
                skipped++
                continue
            }
            try {
                val values: List<MetricValue> = execute(task, zone, nightsWithRhr)
                metricDao.upsertAll(values.map { EntityMappers.metricEntity(it, clock.instant()) })
                logFetched(task, clock.instant())
                done++
                earliest = minOf(earliest ?: task.start, task.start)
            } catch (rate: GarminRateLimitException) {
                budget.onRateLimited(rate.retryAfterSeconds)
                stop = SyncOutcome.Paused(budget.blockedUntil(), done, null)
            } catch (blocked: RequestBlockedException) {
                stop = SyncOutcome.Paused(blocked.until, done, null)
            } catch (missing: MissingApiKeyException) {
                return@withLock SyncOutcome.NotConfigured
            } catch (auth: GarminAuthException) {
                recordState(success = false, message = auth.message, needsReconnect = true)
                return@withLock SyncOutcome.NeedsReconnect
            } catch (api: GarminApiException) {
                if (api.statusCode in 400..499) {
                    // Requête refusée (plage trop longue, endpoint indisponible…) : ne pas la relancer en boucle.
                    logFetched(task, clock.instant())
                    recordState(success = false, message = "${task.endpoint.key} refusé par Garmin (${api.statusCode})", needsReconnect = false)
                    continue
                }
                stop = SyncOutcome.Failure(api.message ?: "Erreur Garmin", retryable = true)
            } catch (io: IOException) {
                stop = SyncOutcome.Failure("Réseau indisponible", retryable = true)
            }
            if (stop != null) break
        }

        val opened: Signal? = earliest?.let { recompute(it, today) }
        if (done > 0) recordState(success = true, message = (stop as? SyncOutcome.Failure)?.message, needsReconnect = false)
        when (val ended = stop) {
            is SyncOutcome.Paused -> {
                recordState(success = done > 0, message = "Limite Garmin atteinte : reprise automatique plus tard.", needsReconnect = false)
                ended.copy(tasksDone = done, openedSignal = opened)
            }
            is SyncOutcome.Failure -> {
                if (done == 0) recordState(success = false, message = ended.message, needsReconnect = false)
                if (done > 0) SyncOutcome.Success(done, skipped, opened) else ended
            }
            else -> if (done == 0 && skipped > 0) SyncOutcome.Paused(null, 0, null) else SyncOutcome.Success(done, skipped, opened)
        }
    }

    /** Recalcule les scores et l'état des signaux (aussi appelé après une saisie de journal). */
    suspend fun recompute(from: LocalDate, to: LocalDate): Signal? {
        val history: MetricHistory = EntityMappers.history(metricDao.all())
        val settings: UserSettings = settingsStore.current()
        val journal: List<JournalEntry> = journalDao.since(to.minusDays(60).atStartOfDay(analysisService.zone).toInstant().toEpochMilli())
            .map(EntityMappers::journal)
        val signals: List<Signal> = signalDao.all().map(EntityMappers::signal)

        var date: LocalDate = from
        while (!date.isAfter(to)) {
            persistScore(analysisService.analyze(date, history, settings, signals, journal))
            date = date.plusDays(1)
        }
        return evaluateSignals(to, history, settings, signals, journal)
    }

    private suspend fun execute(task: FetchTask, zone: ZoneId, nightsWithRhr: MutableSet<LocalDate>): List<MetricValue> {
        val key: String = if (task.start == task.end) task.start.toString() else "${task.start}_${task.end}"
        return when (task.endpoint) {
            GarminEndpoint.SLEEP -> {
                val body: JsonElement? = client.sleepSummaries(task.start, task.end).also { store(task.endpoint.key, key, it) }
                nightValues(GarminMapper.nightsFromSleepSummaries(body), zone, nightsWithRhr)
            }
            GarminEndpoint.SLEEP_DETAIL -> {
                val body: JsonElement? = client.dailySleep(task.start).also { store(task.endpoint.key, key, it) }
                nightValues(listOfNotNull(GarminMapper.nightFromDailySleep(task.start, body, null, null)), zone, nightsWithRhr)
            }
            GarminEndpoint.DAILY_SUMMARIES -> {
                val body: JsonElement? = client.dailySummaries(task.start, task.end).also { store(task.endpoint.key, key, it) }
                dayValues(GarminMapper.daysFromSummaries(body, null, null), nightsWithRhr)
            }
            GarminEndpoint.BODY_BATTERY -> {
                val body: JsonElement? = client.bodyBattery(task.start, task.end).also { store(task.endpoint.key, key, it) }
                dayValues(GarminMapper.daysFromSummaries(null, null, body), nightsWithRhr)
            }
            GarminEndpoint.HRV -> {
                val body: JsonElement? = client.hrvSummaries(task.start, task.end).also { store(task.endpoint.key, key, it) }
                GarminMapper.hrvByDate(body).map { (date, value) -> MetricValue(date, Metric.NIGHT_HRV, value) }
            }
        }
    }

    private fun nightValues(nights: List<NightSummary>, zone: ZoneId, nightsWithRhr: MutableSet<LocalDate>): List<MetricValue> =
        nights.flatMap { night ->
            val values: Map<Metric, Double> = night.metricValues(zone)
            if (Metric.RESTING_HR in values) nightsWithRhr.add(night.date)
            values.map { (metric, value) -> MetricValue(night.date, metric, value) }
        }

    /** Valeurs du jour ; la FC au repos du résumé quotidien sert seulement si la nuit ne l'a pas fournie. */
    private fun dayValues(days: List<DaySummary>, nightsWithRhr: Set<LocalDate>): List<MetricValue> =
        days.flatMap { day ->
            val values: MutableList<MetricValue> = day.metricValues().map { (metric, value) -> MetricValue(day.date, metric, value) }.toMutableList()
            val rhr: Double? = day.restingHeartRate
            if (rhr != null && rhr > 0 && day.date !in nightsWithRhr) values += MetricValue(day.date, Metric.RESTING_HR, rhr)
            values
        }

    private fun nightDates(history: MetricHistory): Set<LocalDate> =
        history.dates().filterTo(mutableSetOf()) { history.value(Metric.SLEEP_DURATION, it) != null }

    private fun incompleteNights(history: MetricHistory): Set<LocalDate> =
        nightDates(history).filterTo(mutableSetOf()) { date -> Metric.NIGHT_DETAIL.any { history.value(it, date) == null } }

    private suspend fun loadFetchLog(today: LocalDate, zone: ZoneId): Map<GarminEndpoint, Map<LocalDate, LocalDateTime>> =
        fetchLogDao.since(today.minusDays(FetchPlanner.WINDOW_DAYS.toLong()).toString())
            .mapNotNull { entry ->
                val endpoint: GarminEndpoint = GarminEndpoint.fromKey(entry.endpoint) ?: return@mapNotNull null
                val date: LocalDate = runCatching { LocalDate.parse(entry.date) }.getOrNull() ?: return@mapNotNull null
                Triple(endpoint, date, LocalDateTime.ofInstant(Instant.ofEpochMilli(entry.fetchedAt), zone))
            }
            .groupBy({ it.first }, { it.second to it.third })
            .mapValues { (_, pairs) -> pairs.toMap() }

    private suspend fun logFetched(task: FetchTask, at: Instant) {
        fetchLogDao.upsertAll(task.dates.map { FetchLogEntity(task.endpoint.key, it.toString(), at.toEpochMilli()) })
    }

    private suspend fun evaluateSignals(
        today: LocalDate,
        history: MetricHistory,
        settings: UserSettings,
        signals: List<Signal>,
        journal: List<JournalEntry>,
    ): Signal? {
        val analyses: Map<LocalDate, DailyAnalysis> = (0L until SIGNAL_LOOKBACK_DAYS).associate { offset ->
            val date: LocalDate = today.minusDays(offset)
            date to analysisService.analyze(date, history, settings, signals, journal)
        }
        val open: Signal? = signals.firstOrNull { it.isOpen }
        return when (val decision = detector.evaluate(today, analyses, open, journal, settings.sensitivity, analysisService.zone)) {
            is SignalDecision.Open -> {
                val id: Long = signalDao.insert(EntityMappers.signalEntity(decision.draft))
                EntityMappers.signal(EntityMappers.signalEntity(decision.draft).copy(id = id))
            }
            is SignalDecision.Update -> {
                signalDao.update(EntityMappers.signalEntity(decision.signal))
                null
            }
            is SignalDecision.Close -> {
                signalDao.update(EntityMappers.signalEntity(decision.signal))
                null
            }
            SignalDecision.None -> null
        }
    }

    private suspend fun persistScore(analysis: DailyAnalysis) {
        if (!analysis.hasNightData) return
        val score: RecoveryScore = analysis.score
        val entity: RecoveryScoreEntity = when (score) {
            is RecoveryScore.Available -> RecoveryScoreEntity(
                date = analysis.date.toString(),
                score = score.value,
                label = score.label.name,
                confidence = score.confidence,
                provisional = score.isProvisional,
                componentsJson = score.components.joinToString(",", "{", "}") { "\"${it.metric.name}\":${it.subScore}" },
                algoVersion = DailyAnalysis.ALGORITHM_VERSION,
                computedAt = clock.millis(),
            )
            is RecoveryScore.Calibrating -> emptyScore(analysis.date, "CALIBRATING")
            is RecoveryScore.Unavailable -> emptyScore(analysis.date, "UNAVAILABLE")
        }
        scoreDao.upsert(entity)
    }

    private fun emptyScore(date: LocalDate, label: String) = RecoveryScoreEntity(
        date = date.toString(), score = null, label = label, confidence = 0.0, provisional = true,
        componentsJson = "{}", algoVersion = DailyAnalysis.ALGORITHM_VERSION, computedAt = clock.millis(),
    )

    private suspend fun store(endpoint: String, key: String, body: JsonElement?) {
        if (body == null) return
        val text: String = body.toString()
        rawPayloadDao.upsert(RawPayloadEntity(endpoint, key, text, text.hashCode(), clock.millis()))
    }

    /** Quand le mapping change de version, re-convertit toutes les réponses brutes déjà stockées, sans requête. */
    private suspend fun remapIfNeeded() {
        if (settingsStore.currentAppState().mapperVersion == GarminMapper.VERSION) return
        val zone: ZoneId = analysisService.zone
        val raw: Map<String, Map<String, JsonElement>> = rawPayloadDao.all()
            .groupBy { it.endpoint }
            .mapValues { (_, items) -> items.associate { it.payloadKey to json.parseToJsonElement(it.json) } }
        val nightsWithRhr: MutableSet<LocalDate> = mutableSetOf()
        val values: MutableList<MetricValue> = mutableListOf()

        for ((_, body) in raw[GarminEndpoint.SLEEP.key].orEmpty()) {
            values += nightValues(GarminMapper.nightsFromSleepSummaries(body), zone, nightsWithRhr)
        }
        // Détail par nuit (et réponses par jour de la version 1 : FC et VFC séparées).
        for ((key, body) in raw[GarminEndpoint.SLEEP_DETAIL.key].orEmpty()) {
            val date: LocalDate = runCatching { LocalDate.parse(key) }.getOrNull() ?: continue
            val night: NightSummary? = GarminMapper.nightFromDailySleep(date, body, raw[LEGACY_HEART_RATE]?.get(key), raw[LEGACY_HRV]?.get(key))
            values += nightValues(listOfNotNull(night), zone, nightsWithRhr)
        }
        for ((_, body) in raw[GarminEndpoint.HRV.key].orEmpty()) {
            GarminMapper.hrvByDate(body).forEach { (date, value) -> values += MetricValue(date, Metric.NIGHT_HRV, value) }
        }
        for ((key, body) in raw[GarminEndpoint.DAILY_SUMMARIES.key].orEmpty()) {
            values += dayValues(GarminMapper.daysFromSummaries(body, raw[LEGACY_STRESS]?.get(key), null), nightsWithRhr)
        }
        for ((_, body) in raw[GarminEndpoint.BODY_BATTERY.key].orEmpty()) {
            values += dayValues(GarminMapper.daysFromSummaries(null, null, body), nightsWithRhr)
        }
        if (values.isNotEmpty()) metricDao.upsertAll(values.map { EntityMappers.metricEntity(it, clock.instant()) })
        settingsStore.setMapperVersion(GarminMapper.VERSION)
    }

    private suspend fun recordState(success: Boolean, message: String?, needsReconnect: Boolean) {
        val now: Long = clock.millis()
        val previous: SyncStateEntity? = syncStateDao.get(SYNC_KEY)
        syncStateDao.upsert(
            SyncStateEntity(
                key = SYNC_KEY,
                lastSuccessAt = if (success) now else previous?.lastSuccessAt,
                lastAttemptAt = now,
                lastError = message,
                needsReconnect = needsReconnect,
            ),
        )
    }

    companion object {
        const val SYNC_KEY: String = "garmin"
        const val SIGNAL_LOOKBACK_DAYS: Long = 7

        private const val LEGACY_HEART_RATE = "dailyHeartRate"
        private const val LEGACY_HRV = "hrv"
        private const val LEGACY_STRESS = "dailyStress"
    }
}
