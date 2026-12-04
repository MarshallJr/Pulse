package io.github.marshalljr.pulse.data.garmin

import io.github.marshalljr.pulse.core.model.Metric
import io.github.marshalljr.pulse.core.model.NightSummary
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.util.Base64
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/**
 * Échantillons au format Garmin Connect connu. À remplacer par de vraies réponses
 * anonymisées capturées avec tools/spike/capture.sh.
 */
class GarminMapperTest {
    private fun parse(text: String): JsonElement = Json.parseToJsonElement(text)

    private val sleep: JsonElement = parse(
        """
        {
          "dailySleepDTO": {
            "calendarDate": "2026-12-04",
            "sleepTimeSeconds": 26280,
            "deepSleepSeconds": 5400,
            "remSleepSeconds": 5100,
            "lightSleepSeconds": 15780,
            "awakeSleepSeconds": 600,
            "sleepStartTimestampGMT": 1764801600000,
            "sleepEndTimestampGMT": 1764828480000,
            "averageSpO2Value": 96.0,
            "lowestSpO2Value": 91,
            "averageRespirationValue": 16.8,
            "avgSleepStress": 31.0,
            "sleepScores": { "overall": { "value": 74 } }
          },
          "restingHeartRate": 62,
          "avgOvernightHrv": 41.0,
          "bodyBatteryChange": 44
        }
        """.trimIndent(),
    )

    @Test
    fun `maps a daily sleep response to night metrics`() {
        val night: NightSummary = assertNotNull(GarminMapper.nightFromDailySleep(LocalDate.of(2026, 12, 4), sleep, null, null))
        val values: Map<Metric, Double> = night.metricValues()
        assertEquals(438.0, values.getValue(Metric.SLEEP_DURATION))
        assertEquals(62.0, values.getValue(Metric.RESTING_HR))
        assertEquals(96.0, values.getValue(Metric.NIGHT_SPO2))
        assertEquals(16.8, values.getValue(Metric.NIGHT_RESPIRATION))
        assertEquals(31.0, values.getValue(Metric.NIGHT_STRESS))
        assertEquals(44.0, values.getValue(Metric.BODY_BATTERY_CHARGE))
        assertEquals(41.0, values.getValue(Metric.NIGHT_HRV))
        assertEquals(40.0, values.getValue(Metric.SLEEP_QUALITY), 0.1)
        assertEquals(Instant.ofEpochMilli(1764801600000), night.sleepStart)
    }

    @Test
    fun `falls back to the heart rate and hrv endpoints`() {
        val sleepWithoutExtras = parse("""{ "dailySleepDTO": { "calendarDate": "2026-12-04", "sleepTimeSeconds": 25200 } }""")
        val heartRate = parse("""{ "calendarDate": "2026-12-04", "restingHeartRate": 57 }""")
        val hrv = parse("""{ "hrvSummary": { "lastNightAvg": 44, "weeklyAvg": 46 } }""")
        val night: NightSummary = assertNotNull(GarminMapper.nightFromDailySleep(LocalDate.of(2026, 12, 4), sleepWithoutExtras, heartRate, hrv))
        assertEquals(57.0, night.restingHeartRate)
        assertEquals(44.0, night.hrvNightAverage)
    }

    @Test
    fun `maps a sleep summaries range with and without envelope`() {
        val range = parse(
            """[
              {"dailySleepDTO":{"calendarDate":"2026-12-03","sleepTimeSeconds":27000,"deepSleepSeconds":6000,"remSleepSeconds":5400,"lightSleepSeconds":15600},"restingHeartRate":55},
              {"calendarDate":"2026-12-04","sleepTimeSeconds":26280,"averageSpO2Value":96,"avgSleepStress":31}
            ]""",
        )
        val nights: List<NightSummary> = GarminMapper.nightsFromSleepSummaries(range)
        assertEquals(listOf(LocalDate.of(2026, 12, 3), LocalDate.of(2026, 12, 4)), nights.map { it.date })
        assertEquals(55.0, nights[0].restingHeartRate)
        assertEquals(100.0, nights[0].metricValues().getValue(Metric.SLEEP_DEEP))
        assertEquals(96.0, nights[1].averageSpo2)
    }

    @Test
    fun `maps an hrv range`() {
        val hrv = parse("""{"hrvSummaries":[{"calendarDate":"2026-12-03","lastNightAvg":43},{"calendarDate":"2026-12-04","lastNightAvg":39}]}""")
        assertEquals(mapOf(LocalDate.of(2026, 12, 3) to 43.0, LocalDate.of(2026, 12, 4) to 39.0), GarminMapper.hrvByDate(hrv))
    }

    @Test
    fun `bedtime is stored as minutes after noon in the local zone`() {
        val night: NightSummary = assertNotNull(GarminMapper.nightFromDailySleep(LocalDate.of(2026, 12, 4), sleep, null, null))
        // 1764801600000 = 22 h 40 UTC un 3 décembre → 23 h 40 à Paris → 11 h 40 après midi.
        assertEquals(700.0, night.metricValues(java.time.ZoneId.of("Europe/Paris")).getValue(Metric.BEDTIME))
    }

    @Test
    fun `an empty night gives nothing`() {
        assertNull(GarminMapper.nightFromDailySleep(LocalDate.of(2026, 12, 4), parse("{}"), null, null))
    }

    @Test
    fun `maps daily summaries with stress and body battery fallbacks`() {
        val summaries = parse(
            """{"data":[{"calendarDate":"2026-12-04","movement":{"steps":8460},
               "activity":{"moderateIntensityMinutes":20,"vigorousIntensityMinutes":6}}]}""",
        )
        val stress = parse("""[{"calendarDate":"2026-12-04","values":{"overallStressLevel":38}}]""")
        val battery = parse("""[{"date":"2026-12-04","charged":44,"drained":44,"highest":78,"lowest":34}]""")
        val day = GarminMapper.daysFromSummaries(summaries, stress, battery).single()
        assertEquals(8460.0, day.steps)
        assertEquals(32.0, day.intensityMinutes)
        assertEquals(38.0, day.averageStress)
        assertEquals(78.0, day.bodyBatteryHigh)
        assertEquals(34.0, day.bodyBatteryLow)
    }

    @Test
    fun `reads the jwt expiration`() {
        val payload: String = Base64.getUrlEncoder().withoutPadding().encodeToString("""{"exp":1764900000}""".toByteArray())
        assertEquals(Instant.ofEpochSecond(1764900000), PersonalApiTokenProvider.expirationOf("header.$payload.signature"))
        assertNull(PersonalApiTokenProvider.expirationOf("not-a-jwt"))
    }
}
