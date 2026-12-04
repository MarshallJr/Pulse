package io.github.marshalljr.pulse.core.data

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Messages courts et calmes pour le résultat d'une synchro lancée à la main. */
object SyncMessages {
    private val TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.FRANCE)

    fun pausedUntil(until: Instant?): String =
        if (until == null) {
            "Budget de requêtes Garmin du jour atteint : l'essentiel est à jour, le reste suivra demain."
        } else {
            "Garmin limite les requêtes : reprise automatique vers ${TIME.format(until.atZone(ZoneId.systemDefault()))}. Rien n'est perdu."
        }

    fun of(outcome: SyncOutcome): String? = when (outcome) {
        is SyncOutcome.Success -> if (outcome.tasksSkipped > 0) {
            "L'essentiel est à jour. Le reste sera récupéré quand le budget de requêtes le permettra."
        } else {
            null
        }
        SyncOutcome.UpToDate -> "Tout est déjà à jour : aucune requête nécessaire."
        is SyncOutcome.Paused -> pausedUntil(outcome.until)
        SyncOutcome.NotConfigured -> "Ajoute ta clé Garmin dans les réglages."
        SyncOutcome.NeedsReconnect -> "Garmin refuse la clé : reconnecte-la dans les réglages."
        is SyncOutcome.Failure -> outcome.message
    }
}
