package io.github.marshalljr.pulse.data.garmin

/** Erreur renvoyée par la Personal API. */
open class GarminApiException(
    val statusCode: Int,
    val path: String,
    message: String,
) : Exception(message)

/** Clé absente, expirée ou révoquée : l'utilisateur doit reconnecter Garmin. */
class GarminAuthException(message: String) : GarminApiException(401, "", message)

/** Trop de requêtes : réessayer après [retryAfterSeconds] secondes. */
class GarminRateLimitException(path: String, val retryAfterSeconds: Long?) :
    GarminApiException(429, path, "Limite de requêtes Garmin atteinte")

/** Aucune clé Personal API enregistrée dans l'appli. */
class MissingApiKeyException : Exception("Aucune clé Garmin Personal API enregistrée")
