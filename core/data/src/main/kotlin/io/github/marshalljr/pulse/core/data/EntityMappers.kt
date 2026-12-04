package io.github.marshalljr.pulse.core.data

import io.github.marshalljr.pulse.core.analytics.SignalDraft
import io.github.marshalljr.pulse.core.database.DailyMetricEntity
import io.github.marshalljr.pulse.core.database.JournalEntryEntity
import io.github.marshalljr.pulse.core.database.SignalEntity
import io.github.marshalljr.pulse.core.database.SyncStateEntity
import io.github.marshalljr.pulse.core.datastore.ApiUsage
import io.github.marshalljr.pulse.core.model.JournalEntry
import io.github.marshalljr.pulse.core.model.JournalType
import io.github.marshalljr.pulse.core.model.Metric
import io.github.marshalljr.pulse.core.model.MetricHistory
import io.github.marshalljr.pulse.core.model.MetricValue
import io.github.marshalljr.pulse.core.model.Signal
import io.github.marshalljr.pulse.core.model.SignalReason
import io.github.marshalljr.pulse.core.model.SyncStatus
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.LocalDate

@Serializable
internal data class SignalReasonDto(
    val metric: String,
    val date: String,
    val value: Double,
    val median: Double,
    val low: Double,
    val high: Double,
    val z: Double,
)

internal object EntityMappers {
    private val json: Json = Json { ignoreUnknownKeys = true }
    private val reasonsSerializer = ListSerializer(SignalReasonDto.serializer())

    fun history(entities: List<DailyMetricEntity>): MetricHistory = MetricHistory.of(
        entities.mapNotNull { entity ->
            val metric: Metric = Metric.fromKey(entity.metric) ?: return@mapNotNull null
            val date: LocalDate = runCatching { LocalDate.parse(entity.date) }.getOrNull() ?: return@mapNotNull null
            MetricValue(date, metric, entity.value)
        },
    )

    fun metricEntity(value: MetricValue, now: Instant): DailyMetricEntity =
        DailyMetricEntity(value.date.toString(), value.metric.name, value.value, now.toEpochMilli())

    fun journal(entity: JournalEntryEntity): JournalEntry =
        JournalEntry(entity.id, JournalType.fromKey(entity.type), Instant.ofEpochMilli(entity.timestamp), entity.note)

    fun signal(entity: SignalEntity): Signal = Signal(
        id = entity.id,
        openedOn = LocalDate.parse(entity.openedOn),
        lastSeenOn = LocalDate.parse(entity.lastSeenOn),
        closedOn = entity.closedOn?.let(LocalDate::parse),
        metrics = entity.metrics.split(',').mapNotNullTo(mutableSetOf()) { Metric.fromKey(it.trim()) },
        reasons = runCatching { json.decodeFromString(reasonsSerializer, entity.reasonsJson) }.getOrDefault(emptyList())
            .mapNotNull { dto ->
                val metric: Metric = Metric.fromKey(dto.metric) ?: return@mapNotNull null
                SignalReason(metric, LocalDate.parse(dto.date), dto.value, dto.median, dto.low, dto.high, dto.z)
            },
        explainedBy = entity.explainedBy.split(',').filter { it.isNotBlank() }.mapTo(mutableSetOf()) { JournalType.fromKey(it.trim()) },
        notifiedAt = entity.notifiedAt?.let(Instant::ofEpochMilli),
    )

    fun signalEntity(signal: Signal): SignalEntity = SignalEntity(
        id = signal.id,
        openedOn = signal.openedOn.toString(),
        lastSeenOn = signal.lastSeenOn.toString(),
        closedOn = signal.closedOn?.toString(),
        metrics = signal.metrics.joinToString(",") { it.name },
        reasonsJson = reasonsJson(signal.reasons),
        explainedBy = signal.explainedBy.joinToString(",") { it.name },
        notifiedAt = signal.notifiedAt?.toEpochMilli(),
    )

    fun signalEntity(draft: SignalDraft): SignalEntity = SignalEntity(
        openedOn = draft.openedOn.toString(),
        lastSeenOn = draft.lastSeenOn.toString(),
        closedOn = null,
        metrics = draft.metrics.joinToString(",") { it.name },
        reasonsJson = reasonsJson(draft.reasons),
        explainedBy = draft.explainedBy.joinToString(",") { it.name },
        notifiedAt = null,
    )

    fun syncStatus(entity: SyncStateEntity?, nightDataUntil: LocalDate?, usage: ApiUsage, today: LocalDate, now: Instant): SyncStatus = SyncStatus(
        lastSuccessAt = entity?.lastSuccessAt?.let(Instant::ofEpochMilli),
        lastAttemptAt = entity?.lastAttemptAt?.let(Instant::ofEpochMilli),
        lastError = entity?.lastError,
        nightDataUntil = nightDataUntil,
        needsReconnect = entity?.needsReconnect ?: false,
        requestsToday = if (usage.day == today) usage.used else 0,
        requestsCap = RequestBudget.DAILY_CAP,
        pausedUntil = usage.blockedUntil?.takeIf { now.isBefore(it) },
    )

    private fun reasonsJson(reasons: List<SignalReason>): String = json.encodeToString(
        reasonsSerializer,
        reasons.map { SignalReasonDto(it.metric.name, it.date.toString(), it.value, it.baselineMedian, it.usualLow, it.usualHigh, it.zScore) },
    )
}
