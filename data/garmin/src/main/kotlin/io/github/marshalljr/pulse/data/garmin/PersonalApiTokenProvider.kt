package io.github.marshalljr.pulse.data.garmin

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.Base64

/** Fournit la clé Personal API stockée (chiffrée) sur le téléphone. */
fun interface ApiKeyProvider {
    suspend fun apiKey(): String?
}

data class BearerToken(val value: String, val expiresAt: Instant)

/**
 * Échange la clé Personal API contre un jeton d'accès (JWT valable 24 h, sans jeton de rafraîchissement).
 * Le jeton est conservé (mémoire + [tokenStore]) et renouvelé une heure avant son expiration :
 * une synchro ne coûte donc pas un appel de jeton à chaque fois.
 */
class PersonalApiTokenProvider(
    private val httpClient: OkHttpClient,
    private val config: GarminConfig,
    private val keyProvider: ApiKeyProvider,
    private val tokenStore: TokenStore = TokenStore.inMemory(),
    private val gate: RequestGate = RequestGate.NONE,
    private val clock: Clock = Clock.systemUTC(),
) {
    private val mutex = Mutex()
    private var cached: BearerToken? = null

    suspend fun token(): BearerToken = mutex.withLock {
        val current: BearerToken? = cached ?: tokenStore.load()
        if (current != null && Duration.between(clock.instant(), current.expiresAt) > REFRESH_MARGIN) {
            cached = current
            return current
        }
        val fresh: BearerToken = requestToken()
        cached = fresh
        tokenStore.save(fresh)
        fresh
    }

    suspend fun invalidate() {
        mutex.withLock {
            cached = null
            tokenStore.save(null)
        }
    }

    private suspend fun requestToken(): BearerToken {
        val key: String = keyProvider.apiKey()?.trim()?.takeIf { it.isNotEmpty() } ?: throw MissingApiKeyException()
        gate.beforeRequest("token")
        val request: Request = Request.Builder()
            .url(config.baseUrl.trimEnd('/') + TOKEN_PATH)
            .header("Accept", "*/*")
            .header("Authorization", "ApiKey $key")
            .post(ByteArray(0).toRequestBody(null))
            .build()
        return withContext(Dispatchers.IO) {
            httpClient.newCall(request).execute().use { response ->
                val body: String = response.body?.string().orEmpty()
                when {
                    response.code == 429 ->
                        throw GarminRateLimitException(TOKEN_PATH, response.header("Retry-After")?.toLongOrNull())
                    response.code == 401 || response.code == 403 ->
                        throw GarminAuthException("Clé Garmin refusée (${response.code}) : elle a peut-être expiré ou été supprimée.")
                    !response.isSuccessful ->
                        throw GarminApiException(response.code, TOKEN_PATH, "Échec de l'obtention du jeton Garmin (${response.code})")
                }
                val jwt: String = body.trim().removeSurrounding("\"")
                BearerToken(jwt, expirationOf(jwt) ?: clock.instant().plus(Duration.ofHours(23)))
            }
        }
    }

    companion object {
        const val TOKEN_PATH: String = "/personalapitoken-service/personal-api/personal-api-key/token"
        private val REFRESH_MARGIN: Duration = Duration.ofHours(1)

        /** Lit le champ `exp` (secondes depuis l'epoch) de la charge utile du JWT. */
        fun expirationOf(jwt: String): Instant? = runCatching {
            val payload: String = jwt.split('.')[1]
            val decoded = String(Base64.getUrlDecoder().decode(payload.padEnd((payload.length + 3) / 4 * 4, '=')))
            val json: JsonObject = Json.parseToJsonElement(decoded).jsonObject
            json["exp"]?.jsonPrimitive?.longOrNull?.let(Instant::ofEpochSecond)
        }.getOrNull()
    }
}
