package io.github.marshalljr.pulse.data.garmin

import java.time.Instant

/**
 * Appelé avant chaque requête HTTP vers Garmin, jeton compris.
 * Sert à compter les appels et à refuser ceux qui dépasseraient le budget du jour.
 */
fun interface RequestGate {
    /** Lève [RequestBlockedException] si la requête ne doit pas partir. */
    suspend fun beforeRequest(name: String)

    companion object {
        val NONE: RequestGate = RequestGate { }
    }
}

/** Requête refusée localement : budget du jour épuisé ou pause après un 429. */
class RequestBlockedException(message: String, val until: Instant?) : Exception(message)

/** Persistance du jeton d'accès (valable 24 h) pour ne pas en redemander un à chaque synchro. */
interface TokenStore {
    suspend fun load(): BearerToken?
    suspend fun save(token: BearerToken?)

    companion object {
        fun inMemory(): TokenStore = object : TokenStore {
            private var token: BearerToken? = null
            override suspend fun load(): BearerToken? = token
            override suspend fun save(token: BearerToken?) {
                this.token = token
            }
        }
    }
}
