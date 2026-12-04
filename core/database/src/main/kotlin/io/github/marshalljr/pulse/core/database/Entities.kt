package io.github.marshalljr.pulse.core.database

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** Réponse brute de Garmin : permet de tout re-convertir si le mapping change, sans retélécharger. */
@Entity(tableName = "raw_payload", primaryKeys = ["endpoint", "payload_key"])
data class RawPayloadEntity(
    val endpoint: String,
    @androidx.room.ColumnInfo(name = "payload_key") val payloadKey: String,
    val json: String,
    val hash: Int,
    @androidx.room.ColumnInfo(name = "fetched_at") val fetchedAt: Long,
)

/** Valeur quotidienne d'un indicateur. Dates au format ISO (AAAA-MM-JJ), triables comme du texte. */
@Entity(
    tableName = "daily_metric",
    primaryKeys = ["date", "metric"],
    indices = [Index("metric")],
)
data class DailyMetricEntity(
    val date: String,
    val metric: String,
    val value: Double,
    @androidx.room.ColumnInfo(name = "updated_at") val updatedAt: Long,
)

@Entity(tableName = "recovery_score")
data class RecoveryScoreEntity(
    @PrimaryKey val date: String,
    val score: Int?,
    val label: String,
    val confidence: Double,
    val provisional: Boolean,
    @androidx.room.ColumnInfo(name = "components_json") val componentsJson: String,
    @androidx.room.ColumnInfo(name = "algo_version") val algoVersion: Int,
    @androidx.room.ColumnInfo(name = "computed_at") val computedAt: Long,
)

@Entity(tableName = "signal")
data class SignalEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @androidx.room.ColumnInfo(name = "opened_on") val openedOn: String,
    @androidx.room.ColumnInfo(name = "last_seen_on") val lastSeenOn: String,
    @androidx.room.ColumnInfo(name = "closed_on") val closedOn: String?,
    /** Noms des indicateurs séparés par des virgules. */
    val metrics: String,
    @androidx.room.ColumnInfo(name = "reasons_json") val reasonsJson: String,
    @androidx.room.ColumnInfo(name = "explained_by") val explainedBy: String,
    @androidx.room.ColumnInfo(name = "notified_at") val notifiedAt: Long?,
)

@Entity(tableName = "journal_entry", indices = [Index("timestamp")])
data class JournalEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: String,
    val timestamp: Long,
    val note: String?,
)

@Entity(tableName = "sync_state")
data class SyncStateEntity(
    @PrimaryKey val key: String,
    @androidx.room.ColumnInfo(name = "last_success_at") val lastSuccessAt: Long?,
    @androidx.room.ColumnInfo(name = "last_attempt_at") val lastAttemptAt: Long?,
    @androidx.room.ColumnInfo(name = "last_error") val lastError: String?,
    @androidx.room.ColumnInfo(name = "needs_reconnect") val needsReconnect: Boolean,
)

/** Dernière récupération réussie d'un endpoint pour une date : évite de retélécharger une journée stable. */
@Entity(tableName = "fetch_log", primaryKeys = ["endpoint", "date"])
data class FetchLogEntity(
    val endpoint: String,
    val date: String,
    @androidx.room.ColumnInfo(name = "fetched_at") val fetchedAt: Long,
)
