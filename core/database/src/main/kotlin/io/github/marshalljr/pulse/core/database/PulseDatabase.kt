package io.github.marshalljr.pulse.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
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
        FetchLogEntity::class,
    ],
    version = 2,
    exportSchema = true,
)
abstract class PulseDatabase : RoomDatabase() {
    abstract fun rawPayloadDao(): RawPayloadDao
    abstract fun dailyMetricDao(): DailyMetricDao
    abstract fun recoveryScoreDao(): RecoveryScoreDao
    abstract fun signalDao(): SignalDao
    abstract fun journalDao(): JournalDao
    abstract fun syncStateDao(): SyncStateDao
    abstract fun fetchLogDao(): FetchLogDao

    companion object {
        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `fetch_log` (`endpoint` TEXT NOT NULL, `date` TEXT NOT NULL, " +
                        "`fetched_at` INTEGER NOT NULL, PRIMARY KEY(`endpoint`, `date`))",
                )
            }
        }
    }
}

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun database(@ApplicationContext context: Context): PulseDatabase =
        Room.databaseBuilder(context, PulseDatabase::class.java, "pulse.db")
            .addMigrations(PulseDatabase.MIGRATION_1_2)
            .build()

    @Provides fun rawPayloadDao(db: PulseDatabase): RawPayloadDao = db.rawPayloadDao()
    @Provides fun dailyMetricDao(db: PulseDatabase): DailyMetricDao = db.dailyMetricDao()
    @Provides fun recoveryScoreDao(db: PulseDatabase): RecoveryScoreDao = db.recoveryScoreDao()
    @Provides fun signalDao(db: PulseDatabase): SignalDao = db.signalDao()
    @Provides fun journalDao(db: PulseDatabase): JournalDao = db.journalDao()
    @Provides fun syncStateDao(db: PulseDatabase): SyncStateDao = db.syncStateDao()
    @Provides fun fetchLogDao(db: PulseDatabase): FetchLogDao = db.fetchLogDao()
}
