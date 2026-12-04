package io.github.marshalljr.pulse.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.marshalljr.pulse.core.model.Sensitivity
import io.github.marshalljr.pulse.core.model.ThemeMode
import io.github.marshalljr.pulse.core.model.UserSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import javax.inject.Inject
import javax.inject.Singleton

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "pulse_settings")

/** Consommation du jour de l'API Garmin. */
data class ApiUsage(
    val day: LocalDate?,
    val used: Int,
    /** Après un 429 : aucune requête avant cette heure. */
    val blockedUntil: Instant?,
)

/** État interne de l'appli (rapports déjà envoyés, rattrapage d'historique…), distinct des réglages visibles. */
data class AppState(
    val lastMorningReportDate: LocalDate?,
    val lastEveningReportDate: LocalDate?,
    val lastSignalNotificationAt: Instant?,
    val backfillDone: Boolean,
    val mapperVersion: Int,
)

@Singleton
class SettingsStore @Inject constructor(
    @ApplicationContext private val context: Context,
    private val secrets: SecretStore,
) {
    private val store: DataStore<Preferences> get() = context.settingsDataStore

    val settings: Flow<UserSettings> = store.data.map { prefs ->
        UserSettings(
            sensitivity = Sensitivity.fromKey(prefs[Keys.SENSITIVITY]),
            morningReportEnabled = prefs[Keys.MORNING_ENABLED] ?: true,
            morningReportTime = prefs[Keys.MORNING_TIME]?.let(::timeOf) ?: LocalTime.of(8, 0),
            eveningReportEnabled = prefs[Keys.EVENING_ENABLED] ?: true,
            eveningReportTime = prefs[Keys.EVENING_TIME]?.let(::timeOf) ?: LocalTime.of(21, 30),
            signalNotificationsEnabled = prefs[Keys.SIGNALS_ENABLED] ?: true,
            sleepNeedMinutes = prefs[Keys.SLEEP_NEED] ?: 450,
            baselineWindowDays = prefs[Keys.WINDOW_DAYS] ?: 28,
            themeMode = prefs[Keys.THEME]?.let { key -> ThemeMode.entries.firstOrNull { it.name == key } } ?: ThemeMode.DARK,
            apiKeyConfigured = prefs[Keys.API_KEY_SET] ?: false,
            apiKeyExpiresOn = prefs[Keys.API_KEY_EXPIRES]?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
        )
    }

    val appState: Flow<AppState> = store.data.map { prefs ->
        AppState(
            lastMorningReportDate = prefs[Keys.LAST_MORNING]?.let(LocalDate::parse),
            lastEveningReportDate = prefs[Keys.LAST_EVENING]?.let(LocalDate::parse),
            lastSignalNotificationAt = prefs[Keys.LAST_SIGNAL_NOTIFICATION]?.let(Instant::ofEpochMilli),
            backfillDone = prefs[Keys.BACKFILL_DONE] ?: false,
            mapperVersion = prefs[Keys.MAPPER_VERSION] ?: 0,
        )
    }

    val apiUsage: Flow<ApiUsage> = store.data.map { prefs ->
        ApiUsage(
            day = prefs[Keys.API_DAY]?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
            used = prefs[Keys.API_USED] ?: 0,
            blockedUntil = prefs[Keys.API_BLOCKED_UNTIL]?.let(Instant::ofEpochMilli),
        )
    }

    suspend fun currentApiUsage(): ApiUsage = apiUsage.first()

    suspend fun saveApiUsage(usage: ApiUsage) {
        store.edit {
            if (usage.day != null) it[Keys.API_DAY] = usage.day.toString() else it.remove(Keys.API_DAY)
            it[Keys.API_USED] = usage.used
            if (usage.blockedUntil != null) it[Keys.API_BLOCKED_UNTIL] = usage.blockedUntil.toEpochMilli() else it.remove(Keys.API_BLOCKED_UNTIL)
        }
    }

    suspend fun saveAccessToken(token: String?, expiresAtMillis: Long) = secrets.saveToken(token, expiresAtMillis)

    suspend fun accessToken(): Pair<String, Long>? = secrets.token()

    suspend fun current(): UserSettings = settings.first()
    suspend fun currentAppState(): AppState = appState.first()

    suspend fun setSensitivity(value: Sensitivity) {
        store.edit { it[Keys.SENSITIVITY] = value.name }
    }
    suspend fun setMorningReport(enabled: Boolean, time: LocalTime) {
        store.edit {
            it[Keys.MORNING_ENABLED] = enabled
            it[Keys.MORNING_TIME] = time.toSecondOfDay() / 60
        }
    }
    suspend fun setEveningReport(enabled: Boolean, time: LocalTime) {
        store.edit {
            it[Keys.EVENING_ENABLED] = enabled
            it[Keys.EVENING_TIME] = time.toSecondOfDay() / 60
        }
    }
    suspend fun setSignalNotifications(enabled: Boolean) {
        store.edit { it[Keys.SIGNALS_ENABLED] = enabled }
    }
    suspend fun setSleepNeed(minutes: Int) {
        store.edit { it[Keys.SLEEP_NEED] = minutes.coerceIn(300, 600) }
    }
    suspend fun setThemeMode(mode: ThemeMode) {
        store.edit { it[Keys.THEME] = mode.name }
    }

    /** Enregistre la clé chiffrée (Tink + Android Keystore) et sa date d'expiration choisie sur Garmin Connect. */
    suspend fun saveApiKey(apiKey: String, expiresOn: LocalDate?) {
        secrets.saveApiKey(apiKey)
        store.edit {
            it[Keys.API_KEY_SET] = true
            if (expiresOn != null) it[Keys.API_KEY_EXPIRES] = expiresOn.toString() else it.remove(Keys.API_KEY_EXPIRES)
        }
    }

    suspend fun clearApiKey() {
        secrets.clear()
        store.edit {
            it[Keys.API_KEY_SET] = false
            it.remove(Keys.API_KEY_EXPIRES)
        }
    }

    suspend fun apiKey(): String? = secrets.apiKey()

    suspend fun markMorningReportSent(date: LocalDate) {
        store.edit { it[Keys.LAST_MORNING] = date.toString() }
    }
    suspend fun markEveningReportSent(date: LocalDate) {
        store.edit { it[Keys.LAST_EVENING] = date.toString() }
    }
    suspend fun markSignalNotified(at: Instant) {
        store.edit { it[Keys.LAST_SIGNAL_NOTIFICATION] = at.toEpochMilli() }
    }
    suspend fun markBackfillDone() {
        store.edit { it[Keys.BACKFILL_DONE] = true }
    }
    suspend fun setMapperVersion(version: Int) {
        store.edit { it[Keys.MAPPER_VERSION] = version }
    }

    private fun timeOf(minutes: Int): LocalTime = LocalTime.of((minutes / 60).coerceIn(0, 23), minutes % 60)

    private object Keys {
        val SENSITIVITY = stringPreferencesKey("sensitivity")
        val MORNING_ENABLED = booleanPreferencesKey("morning_enabled")
        val MORNING_TIME = intPreferencesKey("morning_time")
        val EVENING_ENABLED = booleanPreferencesKey("evening_enabled")
        val EVENING_TIME = intPreferencesKey("evening_time")
        val SIGNALS_ENABLED = booleanPreferencesKey("signals_enabled")
        val SLEEP_NEED = intPreferencesKey("sleep_need")
        val WINDOW_DAYS = intPreferencesKey("window_days")
        val THEME = stringPreferencesKey("theme")
        val API_KEY_SET = booleanPreferencesKey("api_key_set")
        val API_KEY_EXPIRES = stringPreferencesKey("api_key_expires")
        val LAST_MORNING = stringPreferencesKey("last_morning_report")
        val LAST_EVENING = stringPreferencesKey("last_evening_report")
        val LAST_SIGNAL_NOTIFICATION = longPreferencesKey("last_signal_notification")
        val BACKFILL_DONE = booleanPreferencesKey("backfill_done")
        val MAPPER_VERSION = intPreferencesKey("mapper_version")
        val API_DAY = stringPreferencesKey("api_day")
        val API_USED = intPreferencesKey("api_used")
        val API_BLOCKED_UNTIL = longPreferencesKey("api_blocked_until")
    }
}
