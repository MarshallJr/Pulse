package io.github.marshalljr.pulse.data.garmin

import io.github.marshalljr.pulse.core.model.DaySummary
import io.github.marshalljr.pulse.core.model.NightSummary
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import java.time.Instant
import java.time.LocalDate

/**
 * Convertit les réponses brutes Garmin en résumés du domaine.
 *
 * Les noms de champs suivent le format Garmin Connect connu ; tout champ absent donne null.
 * Incrémenter [VERSION] quand le mapping change : les réponses brutes stockées sont alors re-converties.
 */
object GarminMapper {
    const val VERSION: Int = 2

    /**
     * Résumés de sommeil sur une plage (`dailySleepSummariesByDate`) : une nuit par objet,
     * avec ou sans enveloppe `dailySleepDTO`.
     */
    fun nightsFromSleepSummaries(root: JsonElement?): List<NightSummary> =
        JsonLookup.objects(root, listOf("data", "dailySleepSummaries", "sleepSummaries", "dailySleepDTOList", "values", "items"))
            .mapNotNull { night ->
                val dto: JsonElement = JsonLookup.at(night, SLEEP_DTO) ?: night
                val date: LocalDate = dateOf(dto as? JsonObject ?: night) ?: dateOf(night) ?: return@mapNotNull null
                nightFromDailySleep(date, night, null, null)
            }

    /** VFC nocturne moyenne par date, depuis `/hrv-service/hrv/daily/{début}/{fin}`. */
    fun hrvByDate(root: JsonElement?): Map<LocalDate, Double> =
        JsonLookup.objects(root, listOf("hrvSummaries", "data", "values", "items"))
            .mapNotNull { day ->
                val date: LocalDate = dateOf(day) ?: return@mapNotNull null
                val value: Double = JsonLookup.firstNumber(day, listOf(listOf("lastNightAvg")), setOf("lastNightAvg"))
                    ?: return@mapNotNull null
                date to value
            }
            .toMap()

    private val SLEEP_DTO: List<String> = listOf("dailySleepDTO")

    fun nightFromDailySleep(requestedDate: LocalDate, sleep: JsonElement?, heartRate: JsonElement?, hrv: JsonElement?): NightSummary? {
        if (sleep == null && heartRate == null && hrv == null) return null
        val dto: JsonElement? = JsonLookup.at(sleep, SLEEP_DTO) ?: sleep
        val date: LocalDate = JsonLookup.string(JsonLookup.at(dto, listOf("calendarDate")))
            ?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            ?: requestedDate

        fun sleepInt(vararg keys: String): Int? =
            JsonLookup.firstNumber(dto, keys.map { listOf(it) })?.toInt()

        val restingHr: Double? = JsonLookup.firstNumber(sleep, listOf(listOf("restingHeartRate")))
            ?: JsonLookup.firstNumber(heartRate, listOf(listOf("restingHeartRate")), setOf("restingHeartRate"))

        val summary = NightSummary(
            date = date,
            sleepSeconds = sleepInt("sleepTimeSeconds"),
            deepSleepSeconds = sleepInt("deepSleepSeconds"),
            remSleepSeconds = sleepInt("remSleepSeconds"),
            lightSleepSeconds = sleepInt("lightSleepSeconds"),
            awakeSeconds = sleepInt("awakeSleepSeconds"),
            sleepStart = JsonLookup.long(JsonLookup.at(dto, listOf("sleepStartTimestampGMT")))?.let(Instant::ofEpochMilli),
            sleepEnd = JsonLookup.long(JsonLookup.at(dto, listOf("sleepEndTimestampGMT")))?.let(Instant::ofEpochMilli),
            restingHeartRate = restingHr,
            averageSpo2 = JsonLookup.firstNumber(dto, listOf(listOf("averageSpO2Value")), setOf("averageSpO2Value", "averageSpO2")),
            lowestSpo2 = JsonLookup.firstNumber(dto, listOf(listOf("lowestSpO2Value"))),
            averageRespiration = JsonLookup.firstNumber(
                dto,
                listOf(listOf("averageRespirationValue")),
                setOf("averageRespirationValue", "avgSleepRespirationValue"),
            ),
            averageSleepStress = JsonLookup.firstNumber(dto, listOf(listOf("avgSleepStress")), setOf("avgSleepStress")),
            hrvNightAverage = JsonLookup.firstNumber(sleep, listOf(listOf("avgOvernightHrv")))
                ?: JsonLookup.firstNumber(hrv, listOf(listOf("hrvSummary", "lastNightAvg")), setOf("lastNightAvg")),
            bodyBatteryCharge = JsonLookup.firstNumber(sleep, listOf(listOf("bodyBatteryChange")), setOf("bodyBatteryChange")),
            garminSleepScore = JsonLookup.firstNumber(dto, listOf(listOf("sleepScores", "overall", "value"))),
        )
        return summary.takeIf { it.metricValues().isNotEmpty() }
    }

    /** Résumés quotidiens (`/usersummary-service/v2/dailysummaries`), enrichis par le stress et la Body Battery. */
    fun daysFromSummaries(summaries: JsonElement?, stress: JsonElement?, bodyBattery: JsonElement?): List<DaySummary> {
        val byDate: MutableMap<LocalDate, DaySummary> = sortedMapOf()

        for (day in JsonLookup.objects(summaries)) {
            val date: LocalDate = dateOf(day) ?: continue
            val moderate: Double? = JsonLookup.findNumber(day, setOf("moderateIntensityMinutes"))
            val vigorous: Double? = JsonLookup.findNumber(day, setOf("vigorousIntensityMinutes"))
            val intensity: Double? = JsonLookup.findNumber(day, setOf("intensityMinutes", "totalIntensityMinutes"))
                ?: if (moderate != null || vigorous != null) (moderate ?: 0.0) + 2 * (vigorous ?: 0.0) else null
            byDate[date] = DaySummary(
                date = date,
                steps = JsonLookup.firstNumber(day, listOf(listOf("movement", "steps")), setOf("totalSteps", "steps")),
                intensityMinutes = intensity,
                averageStress = JsonLookup.findNumber(day, setOf("averageStressLevel", "avgStressLevel", "overallStressLevel")),
                bodyBatteryHigh = JsonLookup.findNumber(day, setOf("bodyBatteryHighestValue", "highestBodyBattery")),
                bodyBatteryLow = JsonLookup.findNumber(day, setOf("bodyBatteryLowestValue", "lowestBodyBattery")),
                restingHeartRate = JsonLookup.findNumber(day, setOf("restingHeartRate")),
            )
        }

        for (day in JsonLookup.objects(stress)) {
            val date: LocalDate = dateOf(day) ?: continue
            val level: Double = JsonLookup.findNumber(day, setOf("overallStressLevel", "averageStressLevel")) ?: continue
            val current: DaySummary = byDate[date] ?: DaySummary(date)
            if (current.averageStress == null) byDate[date] = current.copy(averageStress = level)
        }

        for (day in JsonLookup.objects(bodyBattery)) {
            val date: LocalDate = dateOf(day) ?: continue
            val current: DaySummary = byDate[date] ?: DaySummary(date)
            byDate[date] = current.copy(
                bodyBatteryHigh = current.bodyBatteryHigh ?: JsonLookup.findNumber(day, setOf("highest", "bodyBatteryHighestValue")),
                bodyBatteryLow = current.bodyBatteryLow ?: JsonLookup.findNumber(day, setOf("lowest", "bodyBatteryLowestValue")),
            )
        }
        return byDate.values.toList()
    }

    private fun dateOf(day: JsonObject): LocalDate? =
        listOf("calendarDate", "date", "summaryDate")
            .firstNotNullOfOrNull { key -> JsonLookup.string(day[key]) }
            ?.take(10)
            ?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
}
