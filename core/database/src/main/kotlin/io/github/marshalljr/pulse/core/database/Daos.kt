package io.github.marshalljr.pulse.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface RawPayloadDao {
    @Upsert
    suspend fun upsert(payload: RawPayloadEntity)

    @Query("SELECT * FROM raw_payload WHERE endpoint = :endpoint AND payload_key = :key")
    suspend fun get(endpoint: String, key: String): RawPayloadEntity?

    @Query("SELECT * FROM raw_payload")
    suspend fun all(): List<RawPayloadEntity>
}

@Dao
interface DailyMetricDao {
    @Upsert
    suspend fun upsertAll(values: List<DailyMetricEntity>)

    @Query("SELECT * FROM daily_metric")
    fun observeAll(): Flow<List<DailyMetricEntity>>

    @Query("SELECT * FROM daily_metric")
    suspend fun all(): List<DailyMetricEntity>

    @Query("SELECT MAX(date) FROM daily_metric WHERE metric IN (:metrics)")
    suspend fun latestDate(metrics: List<String>): String?

    @Query("SELECT MAX(date) FROM daily_metric WHERE metric IN (:metrics)")
    fun observeLatestDate(metrics: List<String>): Flow<String?>
}

@Dao
interface RecoveryScoreDao {
    @Upsert
    suspend fun upsert(score: RecoveryScoreEntity)

    @Query("SELECT * FROM recovery_score WHERE date BETWEEN :from AND :to ORDER BY date")
    fun observeRange(from: String, to: String): Flow<List<RecoveryScoreEntity>>
}

@Dao
interface SignalDao {
    @Insert
    suspend fun insert(signal: SignalEntity): Long

    @Update
    suspend fun update(signal: SignalEntity)

    @Query("SELECT * FROM signal WHERE closed_on IS NULL ORDER BY opened_on DESC LIMIT 1")
    suspend fun open(): SignalEntity?

    @Query("SELECT * FROM signal ORDER BY opened_on DESC")
    fun observeAll(): Flow<List<SignalEntity>>

    @Query("SELECT * FROM signal")
    suspend fun all(): List<SignalEntity>

    @Query("SELECT * FROM signal WHERE id = :id")
    fun observe(id: Long): Flow<SignalEntity?>
}

@Dao
interface JournalDao {
    @Insert
    suspend fun insert(entry: JournalEntryEntity): Long

    @Query("DELETE FROM journal_entry WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT * FROM journal_entry ORDER BY timestamp DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<JournalEntryEntity>>

    @Query("SELECT * FROM journal_entry WHERE timestamp >= :from ORDER BY timestamp")
    suspend fun since(from: Long): List<JournalEntryEntity>

    @Query("SELECT * FROM journal_entry")
    fun observeAll(): Flow<List<JournalEntryEntity>>
}

@Dao
interface SyncStateDao {
    @Upsert
    suspend fun upsert(state: SyncStateEntity)

    @Query("SELECT * FROM sync_state WHERE `key` = :key")
    suspend fun get(key: String): SyncStateEntity?

    @Query("SELECT * FROM sync_state WHERE `key` = :key")
    fun observe(key: String): Flow<SyncStateEntity?>
}

@Dao
interface FetchLogDao {
    @Upsert
    suspend fun upsertAll(entries: List<FetchLogEntity>)

    @Query("SELECT * FROM fetch_log WHERE date >= :from")
    suspend fun since(from: String): List<FetchLogEntity>
}
