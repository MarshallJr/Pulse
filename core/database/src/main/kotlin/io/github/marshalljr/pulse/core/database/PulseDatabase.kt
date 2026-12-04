package io.github.marshalljr.pulse.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Database(
    entities = [
        RawPayloadEntity::class,
        DailyMetricEntity::class,
        RecoveryScoreEntity::class,
        SignalEntity::class,
        JournalEntryEntity::class,
        SyncStateEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class PulseDatabase : RoomDatabase() {
    abstract fun rawPayloadDao(): RawPayloadDao
    abstract fun dailyMetricDao(): DailyMetricDao
    abstract fun recoveryScoreDao(): RecoveryScoreDao
    abstract fun signalDao(): SignalDao
    abstract fun journalDao(): JournalDao
    abstract fun syncStateDao(): SyncStateDao
}

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun database(@ApplicationContext context: Context): PulseDatabase =
        Room.databaseBuilder(context, PulseDatabase::class.java, "pulse.db").build()

    @Provides fun rawPayloadDao(db: PulseDatabase): RawPayloadDao = db.rawPayloadDao()
    @Provides fun dailyMetricDao(db: PulseDatabase): DailyMetricDao = db.dailyMetricDao()
    @Provides fun recoveryScoreDao(db: PulseDatabase): RecoveryScoreDao = db.recoveryScoreDao()
    @Provides fun signalDao(db: PulseDatabase): SignalDao = db.signalDao()
    @Provides fun journalDao(db: PulseDatabase): JournalDao = db.journalDao()
    @Provides fun syncStateDao(db: PulseDatabase): SyncStateDao = db.syncStateDao()
}
