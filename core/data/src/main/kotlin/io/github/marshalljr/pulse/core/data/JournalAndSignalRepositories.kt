package io.github.marshalljr.pulse.core.data

import io.github.marshalljr.pulse.core.database.JournalDao
import io.github.marshalljr.pulse.core.database.JournalEntryEntity
import io.github.marshalljr.pulse.core.database.SignalDao
import io.github.marshalljr.pulse.core.model.JournalEntry
import io.github.marshalljr.pulse.core.model.JournalType
import io.github.marshalljr.pulse.core.model.Signal
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Clock
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class JournalRepository @Inject constructor(
    private val journalDao: JournalDao,
    private val clock: Clock,
) {
    fun observeRecent(limit: Int = 30): Flow<List<JournalEntry>> =
        journalDao.observeRecent(limit).map { list -> list.map(EntityMappers::journal) }

    /** Saisie en un tap : horodatage à maintenant. */
    suspend fun add(type: JournalType, note: String? = null, at: Instant = clock.instant()): Long =
        journalDao.insert(JournalEntryEntity(type = type.name, timestamp = at.toEpochMilli(), note = note?.trim()?.takeIf { it.isNotEmpty() }))

    suspend fun delete(id: Long) = journalDao.delete(id)
}

@Singleton
class SignalRepository @Inject constructor(
    private val signalDao: SignalDao,
) {
    fun observeAll(): Flow<List<Signal>> = signalDao.observeAll().map { list -> list.map(EntityMappers::signal) }

    fun observe(id: Long): Flow<Signal?> = signalDao.observe(id).map { entity -> entity?.let(EntityMappers::signal) }

    suspend fun markNotified(signal: Signal, at: Instant) {
        signalDao.update(EntityMappers.signalEntity(signal.copy(notifiedAt = at)))
    }
}
