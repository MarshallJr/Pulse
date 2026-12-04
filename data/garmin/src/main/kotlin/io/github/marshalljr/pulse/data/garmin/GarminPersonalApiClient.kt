package io.github.marshalljr.pulse.data.garmin

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.time.LocalDate

data class GarminConfig(
    val baseUrl: String = "https://personal.connectapi.garmin.com",
)

/**
 * Client de la Garmin Connect Personal API (lecture seule).
 * Chemins repris du client Python officiel de Garmin (garmin/connect-personal-api-python).
 */
class GarminPersonalApiClient(
    private val httpClient: OkHttpClient,
    private val config: GarminConfig,
    private val tokenProvider: PersonalApiTokenProvider,
    private val gate: RequestGate = RequestGate.NONE,
    private val json: Json = DEFAULT_JSON,
) {
    /** Résumés de sommeil sur une plage : un seul appel pour plusieurs nuits. */
    suspend fun sleepSummaries(start: LocalDate, end: LocalDate): JsonElement? =
        get("/sleep-service/sleep/dailySleepSummariesByDate", mapOf("startDate" to start.toString(), "endDate" to end.toString()))

    /** Résumés de VFC sur une plage. */
    suspend fun hrvSummaries(start: LocalDate, end: LocalDate): JsonElement? =
        get("/hrv-service/hrv/daily/$start/$end")

    /** Détail complet d'une nuit (SpO2, respiration, stress…), un appel par nuit : utilisé seulement en complément. */
    suspend fun dailySleep(date: LocalDate): JsonElement? =
        get("/sleep-service/sleep/dailySleep", mapOf("date" to date.toString()))

    suspend fun dailyHeartRate(date: LocalDate): JsonElement? =
        get("/wellness-service/wellness/dailyHeartRate", mapOf("date" to date.toString()))

    suspend fun hrv(date: LocalDate): JsonElement? = get("/hrv-service/hrv/$date")

    suspend fun dailySummaries(start: LocalDate, end: LocalDate): JsonElement? =
        get("/usersummary-service/v2/dailysummaries", mapOf("startDate" to start.toString(), "endDate" to end.toString()))

    suspend fun dailyStress(start: LocalDate, end: LocalDate): JsonElement? =
        get("/usersummary-service/stats/stress/daily/$start/$end")

    suspend fun bodyBattery(start: LocalDate, end: LocalDate): JsonElement? =
        get("/wellness-service/wellness/bodyBattery/reports/daily", mapOf("startDate" to start.toString(), "endDate" to end.toString()))

    /**
     * GET authentifié. Renvoie null pour une réponse vide ou un 404 (pas de données ce jour-là).
     * Sur un 401, le jeton est renouvelé une fois avant d'abandonner.
     */
    suspend fun get(path: String, params: Map<String, String> = emptyMap()): JsonElement? {
        return try {
            execute(path, params)
        } catch (unauthorized: UnauthorizedOnce) {
            tokenProvider.invalidate()
            try {
                execute(path, params)
            } catch (again: UnauthorizedOnce) {
                throw GarminAuthException("Garmin refuse l'accès : reconnecte ta clé Personal API.")
            }
        }
    }

    private suspend fun execute(path: String, params: Map<String, String>): JsonElement? {
        val token: BearerToken = tokenProvider.token()
        gate.beforeRequest(path)
        val url: HttpUrl = (config.baseUrl.trimEnd('/') + path).toHttpUrl().newBuilder().apply {
            params.forEach { (name, value) -> addQueryParameter(name, value) }
        }.build()
        val request: Request = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("Authorization", "Bearer ${token.value}")
            .get()
            .build()
        return withContext(Dispatchers.IO) {
            httpClient.newCall(request).execute().use { response ->
                val body: String = response.body?.string().orEmpty()
                when {
                    response.code == 401 -> throw UnauthorizedOnce()
                    response.code == 404 || response.code == 204 -> null
                    response.code == 429 -> throw GarminRateLimitException(path, response.header("Retry-After")?.toLongOrNull())
                    !response.isSuccessful -> throw GarminApiException(response.code, path, "Erreur Garmin ${response.code} sur $path")
                    body.isBlank() -> null
                    else -> json.parseToJsonElement(body)
                }
            }
        }
    }

    private class UnauthorizedOnce : Exception()

    companion object {
        val DEFAULT_JSON: Json = Json { ignoreUnknownKeys = true; isLenient = true }
    }
}
