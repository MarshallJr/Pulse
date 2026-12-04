package io.github.marshalljr.pulse.core.model

import java.time.Instant
import java.time.LocalDate

/** Raison chiffrée d'un signal : un indicateur, une nuit. */
data class SignalReason(
    val metric: Metric,
    val date: LocalDate,
    val value: Double,
    val baselineMedian: Double,
    val usualLow: Double,
    val usualHigh: Double,
    val zScore: Double,
)

/** Signal : plusieurs indicateurs physiologiques hors de la plage habituelle sur plusieurs nuits. */
data class Signal(
    val id: Long,
    val openedOn: LocalDate,
    val lastSeenOn: LocalDate,
    val closedOn: LocalDate?,
    val metrics: Set<Metric>,
    val reasons: List<SignalReason>,
    val explainedBy: Set<JournalType>,
    val notifiedAt: Instant?,
) {
    val isOpen: Boolean get() = closedOn == null
}

/** État de la synchronisation, pour afficher la fraîcheur des données. */
data class SyncStatus(
    val lastSuccessAt: Instant?,
    val lastAttemptAt: Instant?,
    val lastError: String?,
    val nightDataUntil: LocalDate?,
    val needsReconnect: Boolean,
    /** Requêtes Garmin envoyées aujourd'hui, sur [requestsCap]. */
    val requestsToday: Int = 0,
    val requestsCap: Int = 0,
    /** Après une limite Garmin : aucune requête avant cette heure. */
    val pausedUntil: Instant? = null,
)
