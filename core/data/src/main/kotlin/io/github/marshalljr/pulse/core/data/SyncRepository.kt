package io.github.marshalljr.pulse.core.data

import io.github.marshalljr.pulse.core.analytics.DailyAnalysis
import io.github.marshalljr.pulse.core.analytics.RecoveryScore
import io.github.marshalljr.pulse.core.analytics.SignalDecision
import io.github.marshalljr.pulse.core.analytics.SignalDetector
import io.github.marshalljr.pulse.core.database.DailyMetricDao
import io.github.marshalljr.pulse.core.database.JournalDao
import io.github.marshalljr.pulse.core.database.RawPayloadDao
import io.github.marshalljr.pulse.core.database.RawPayloadEntity
import io.github.marshalljr.pulse.core.database.RecoveryScoreDao
import io.github.marshalljr.pulse.core.database.RecoveryScoreEntity
import io.github.marshalljr.pulse.core.database.SignalDao
import io.github.marshalljr.pulse.core.database.SyncStateDao
import io.github.marshalljr.pulse.core.database.SyncStateEntity
import io.github.marshalljr.pulse.core.datastore.SettingsStore
import io.github.marshalljr.pulse.core.model.JournalEntry
import io.github.marshalljr.pulse.core.model.MetricHistory
import io.github.marshalljr.pulse.core.model.MetricValue
import io.github.marshalljr.pulse.core.model.Signal
import io.github.marshalljr.pulse.core.model.UserSettings
import io.github.marshalljr.pulse.data.garmin.GarminApiException
import io.github.marshalljr.pulse.data.garmin.GarminAuthException
import io.github.marshalljr.pulse.data.garmin.GarminMapper
import io.github.marshalljr.pulse.data.garmin.GarminPersonalApiClient
import io.github.marshalljr.pulse.data.garmin.GarminRateLimitException
import io.github.marshalljr.pulse.data.garmin.MissingApiKeyException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

sealed interface SyncOutcome {
    /** [openedSignal] : signal ouvert par cette synchro, à notifier éventuellement. */
    data class Success(val nightsFetched: Int, val openedSignal: Signal?) : SyncOutcome
    data object NotConfigured : SyncOutcome
    data object NeedsReconnect : SyncOutcome
    data class Failure(val message: String, val retryable: Boolean) : SyncOutcome
}

/**
 * Synchronisation avec la Personal API : re-télécharge toujours les [RECENT_DAYS] derniers jours
 * (Garmin corrige ses résumés après une synchro tardive de la montre), stocke le brut, convertit,
 * puis recalcule scores et signaux.
 */
@Singleton
class SyncRepository @Inject constructor(
    private val client: GarminPersonalApiClient,
    private val rawPayloadDao: RawPayloadDao,
    private val metricDao: DailyMetricDao,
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

    suspend fun sync(): SyncOutcome = mutex.withLock {
        val attemptAt: Instant = clock.instant()
        if (settingsStore.apiKey() == null) return@withLock SyncOutcome.NotConfigured
        remapIfNeeded()

        val today: LocalDate = analysisService.today()
        val backfillDone: Boolean = settingsStore.currentAppState().backfillDone
        val from: LocalDate = today.minusDays(if (backfillDone) RECENT_DAYS - 1L else BACKFILL_DAYS - 1L)

        val outcome: SyncOutcome = try {
            val values: MutableList<MetricValue> = mutableListOf()
            var nights = 0
            var date: LocalDate = from
            while (!date.isAfter(today)) {
                val night: List<MetricValue> = fetchNight(date)
                if (night.isNotEmpty()) nights++
                values += night
                date = date.plusDays(1)
            }
            values += fetchDays(from, today)
            metricDao.upsertAll(values.map { EntityMappers.metricEntity(it, attemptAt) })
            if (!backfillDone) settingsStore.markBackfillDone()

            syncStateDao.upsert(SyncStateEntity(SYNC_KEY, attemptAt.toEpochMilli(), attemptAt.toEpochMilli(), null, false))
            val opened: Signal? = recompute(from, today)
            SyncOutcome.Success(nights, opened)
        } catch (missing: MissingApiKeyException) {
            SyncOutcome.NotConfigured
        } catch (auth: GarminAuthException) {
            recordFailure(attemptAt, auth.message, needsReconnect = true)
            SyncOutcome.NeedsReconnect
        } catch (rate: GarminRateLimitException) {
            recordFailure(attemptAt, "Garmin limite les requêtes, nouvel essai plus tard.", needsReconnect = false)
            SyncOutcome.Failure("Limite de requêtes Garmin", retryable = true)
        } catch (api: GarminApiException) {
            recordFailure(attemptAt, api.message, needsReconnect = false)
            SyncOutcome.Failure(api.message ?: "Erreur Garmin", retryable = api.statusCode >= 500)
        } catch (io: IOException) {
            recordFailure(attemptAt, "Réseau indisponible", needsReconnect = false)
            SyncOutcome.Failure("Réseau indisponible", retryable = true)
        }
        outcome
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

    private suspend fun fetchNight(date: LocalDate): List<MetricValue> {
        val sleep: JsonElement? = client.dailySleep(date).also { store(ENDPOINT_SLEEP, date.toString(), it) }
        val heartRate: JsonElement? = client.dailyHeartRate(date).also { store(ENDPOINT_HEART_RATE, date.toString(), it) }
        val hrv: JsonElement? = optional { client.hrv(date) }.also { store(ENDPOINT_HRV, date.toString(), it) }
        return GarminMapper.nightFromDailySleep(date, sleep, heartRate, hrv)
            ?.let { night -> night.metricValues().map { (metric, value) -> MetricValue(night.date, metric, value) } }
            .orEmpty()
    }

    private suspend fun fetchDays(from: LocalDate, to: LocalDate): List<MetricValue> {
        val values: MutableList<MetricValue> = mutableListOf()
        var start: LocalDate = from
        while (!start.isAfter(to)) {
            val end: LocalDate = minOf(start.plusDays(RANGE_CHUNK_DAYS - 1L), to)
            val key = "${start}_$end"
            val summaries: JsonElement? = client.dailySummaries(start, end).also { store(ENDPOINT_SUMMARIES, key, it) }
            val stress: JsonElement? = optional { client.dailyStress(start, end) }.also { store(ENDPOINT_STRESS, key, it) }
            val battery: JsonElement? = optional { client.bodyBattery(start, end) }.also { store(ENDPOINT_BODY_BATTERY, key, it) }
            for (day in GarminMapper.daysFromSummaries(summaries, stress, battery)) {
                day.metricValues().forEach { (metric, value) -> values += MetricValue(day.date, metric, value) }
            }
            start = end.plusDays(1)
        }
        return values
    }

    /** Endpoint secondaire : une erreur (hors authentification) ne doit pas faire échouer toute la synchro. */
    private suspend fun optional(call: suspend () -> JsonElement?): JsonElement? = try {
        call()
    } catch (auth: GarminAuthException) {
        throw auth
    } catch (rate: GarminRateLimitException) {
        throw rate
    } catch (other: GarminApiException) {
        null
    }

    private suspend fun store(endpoint: String, key: String, body: JsonElement?) {
        if (body == null) return
        val text: String = body.toString()
        rawPayloadDao.upsert(RawPayloadEntity(endpoint, key, text, text.hashCode(), clock.millis()))
    }

    /** Quand le mapping change de version, re-convertit toutes les réponses brutes déjà stockées. */
    private suspend fun remapIfNeeded() {
        if (settingsStore.currentAppState().mapperVersion == GarminMapper.VERSION) return
        val raw: Map<String, Map<String, JsonElement>> = rawPayloadDao.all()
            .groupBy { it.endpoint }
            .mapValues { (_, items) -> items.associate { it.payloadKey to json.parseToJsonElement(it.json) } }
        val values: MutableList<MetricValue> = mutableListOf()
        val nightKeys: Set<String> = raw[ENDPOINT_SLEEP].orEmpty().keys + raw[ENDPOINT_HEART_RATE].orEmpty().keys
        for (key in nightKeys) {
            val date: LocalDate = runCatching { LocalDate.parse(key) }.getOrNull() ?: continue
            GarminMapper.nightFromDailySleep(date, raw[ENDPOINT_SLEEP]?.get(key), raw[ENDPOINT_HEART_RATE]?.get(key), raw[ENDPOINT_HRV]?.get(key))
                ?.let { night -> night.metricValues().forEach { (metric, value) -> values += MetricValue(night.date, metric, value) } }
        }
        for ((key, summaries) in raw[ENDPOINT_SUMMARIES].orEmpty()) {
            for (day in GarminMapper.daysFromSummaries(summaries, raw[ENDPOINT_STRESS]?.get(key), raw[ENDPOINT_BODY_BATTERY]?.get(key))) {
                day.metricValues().forEach { (metric, value) -> values += MetricValue(day.date, metric, value) }
            }
        }
        if (values.isNotEmpty()) metricDao.upsertAll(values.map { EntityMappers.metricEntity(it, clock.instant()) })
        settingsStore.setMapperVersion(GarminMapper.VERSION)
    }

    private suspend fun recordFailure(at: Instant, message: String?, needsReconnect: Boolean) {
        val previous: SyncStateEntity? = syncStateDao.get(SYNC_KEY)
        syncStateDao.upsert(
            SyncStateEntity(SYNC_KEY, previous?.lastSuccessAt, at.toEpochMilli(), message, needsReconnect),
        )
    }

    companion object {
        const val SYNC_KEY: String = "garmin"
        const val RECENT_DAYS: Int = 4
        const val BACKFILL_DAYS: Int = 42
        const val RANGE_CHUNK_DAYS: Int = 28
        const val SIGNAL_LOOKBACK_DAYS: Long = 7

        private const val ENDPOINT_SLEEP = "dailySleep"
        private const val ENDPOINT_HEART_RATE = "dailyHeartRate"
        private const val ENDPOINT_HRV = "hrv"
        private const val ENDPOINT_SUMMARIES = "dailySummaries"
        private const val ENDPOINT_STRESS = "dailyStress"
        private const val ENDPOINT_BODY_BATTERY = "bodyBattery"
    }
}
