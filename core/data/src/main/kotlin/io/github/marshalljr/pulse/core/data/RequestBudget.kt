package io.github.marshalljr.pulse.core.data

import io.github.marshalljr.pulse.core.datastore.ApiUsage
import io.github.marshalljr.pulse.core.datastore.SettingsStore
import io.github.marshalljr.pulse.data.garmin.RequestBlockedException
import io.github.marshalljr.pulse.data.garmin.RequestGate
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Budget quotidien de requêtes Garmin, jeton compris.
 *
 * Garmin ne publie pas de quota pour la Personal API ; des utilisateurs observent des 429 après
 * une cinquantaine de requêtes par jour. [DAILY_CAP] reste volontairement en dessous.
 * Après un 429, plus aucune requête jusqu'à [blockedUntil].
 */
@Singleton
class RequestBudget @Inject constructor(
    private val settingsStore: SettingsStore,
    private val clock: Clock,
) : RequestGate {
    private val mutex = Mutex()

    override suspend fun beforeRequest(name: String) {
        mutex.withLock {
            val usage: ApiUsage = today()
            val now: Instant = clock.instant()
            val blocked: Instant? = usage.blockedUntil
            if (blocked != null && now.isBefore(blocked)) {
                throw RequestBlockedException("Pause après une limite Garmin", blocked)
            }
            if (usage.used >= DAILY_CAP) {
                throw RequestBlockedException("Budget quotidien de $DAILY_CAP requêtes atteint", nextReset())
            }
            settingsStore.saveApiUsage(usage.copy(used = usage.used + 1, blockedUntil = null))
        }
    }

    /** Vrai si une requête de cette priorité laisse assez de réserve pour les suivantes. */
    suspend fun canSpend(priority: FetchPriority, cost: Int = 1): Boolean = mutex.withLock {
        val usage: ApiUsage = today()
        val blocked: Instant? = usage.blockedUntil
        if (blocked != null && clock.instant().isBefore(blocked)) return@withLock false
        DAILY_CAP - usage.used - cost >= priority.reserve
    }

    suspend fun blockedUntil(): Instant? = mutex.withLock {
        today().blockedUntil?.takeIf { clock.instant().isBefore(it) }
    }

    /**
     * Garmin a répondu 429. On respecte Retry-After s'il est fourni ; sinon on attend la remise à zéro
     * présumée (prochain jour à 1 h 30, heure locale) et au moins quatre heures.
     */
    suspend fun onRateLimited(retryAfterSeconds: Long?) {
        mutex.withLock {
            val now: Instant = clock.instant()
            val until: Instant = if (retryAfterSeconds != null && retryAfterSeconds > 0) {
                now.plusSeconds(retryAfterSeconds)
            } else {
                maxOf(nextReset(), now.plus(MIN_PAUSE))
            }
            settingsStore.saveApiUsage(today().copy(blockedUntil = until))
        }
    }

    private suspend fun today(): ApiUsage {
        val usage: ApiUsage = settingsStore.currentApiUsage()
        val day: LocalDate = LocalDate.now(clock)
        return if (usage.day == day) usage else ApiUsage(day = day, used = 0, blockedUntil = usage.blockedUntil)
    }

    private fun nextReset(): Instant =
        LocalDate.now(clock).plusDays(1).atTime(RESET_TIME).atZone(clock.zone).toInstant()

    companion object {
        const val DAILY_CAP: Int = 40
        private val RESET_TIME: LocalTime = LocalTime.of(1, 30)
        private val MIN_PAUSE: Duration = Duration.ofHours(4)
    }
}
