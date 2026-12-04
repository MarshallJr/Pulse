package io.github.marshalljr.pulse.core.data

import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FetchPlannerTest {
    private val today: LocalDate = LocalDate.of(2026, 12, 4)

    private fun input(
        now: LocalDateTime = today.atTime(8, 0),
        fetchLog: Map<GarminEndpoint, Map<LocalDate, LocalDateTime>> = emptyMap(),
        nights: Set<LocalDate> = emptySet(),
        incomplete: Set<LocalDate> = emptySet(),
        force: Boolean = false,
    ) = FetchPlanner.Input(today, now, fetchLog, nights, incomplete, force)

    /** Toutes les dates de la fenêtre récupérées à [at]. */
    private fun allFetched(at: LocalDateTime, vararg endpoints: GarminEndpoint): Map<GarminEndpoint, Map<LocalDate, LocalDateTime>> =
        endpoints.associateWith { (0 until FetchPlanner.WINDOW_DAYS).associate { today.minusDays(it.toLong()) to at } }

    @Test
    fun `first sync backfills 42 days with ranges, essential first, in 8 calls`() {
        val tasks: List<FetchTask> = FetchPlanner.plan(input())
        assertEquals(8, tasks.size)
        assertEquals(listOf(GarminEndpoint.SLEEP, GarminEndpoint.DAILY_SUMMARIES), tasks.take(2).map { it.endpoint }.sorted())
        assertTrue(tasks.all { it.dates.size <= FetchPlanner.MAX_RANGE_DAYS })
        val sleepDays: Int = tasks.filter { it.endpoint == GarminEndpoint.SLEEP }.sumOf { it.dates.size }
        assertEquals(42, sleepDays)
        // La VFC du jour n'est pas demandée tant que la nuit n'est pas arrivée.
        assertTrue(tasks.none { it.endpoint == GarminEndpoint.HRV && today in it.dates })
    }

    @Test
    fun `settled days are never fetched again`() {
        val yesterdayEvening: LocalDateTime = today.minusDays(1).atTime(22, 0)
        val log = allFetched(yesterdayEvening, *GarminEndpoint.entries.filter { it.ranged }.toTypedArray())
        val tasks: List<FetchTask> = FetchPlanner.plan(input(fetchLog = log))
        // Seuls aujourd'hui et hier (pas encore stables) peuvent revenir.
        assertTrue(tasks.flatMap { it.dates }.all { it >= today.minusDays(1) }, tasks.toString())
    }

    @Test
    fun `morning polling for the night is spaced by 45 minutes`() {
        val fetched: LocalDateTime = today.atTime(7, 30)
        val log = allFetched(today.atTime(7, 30), GarminEndpoint.SLEEP)
        assertTrue(FetchPlanner.plan(input(now = fetched.plusMinutes(20), fetchLog = log)).none { it.endpoint == GarminEndpoint.SLEEP })
        assertTrue(FetchPlanner.plan(input(now = fetched.plusMinutes(50), fetchLog = log)).any { it.endpoint == GarminEndpoint.SLEEP })
    }

    @Test
    fun `night details are fetched for at most three incomplete nights, most recent first`() {
        val log = allFetched(today.atTime(9, 0), *GarminEndpoint.entries.filter { it.ranged }.toTypedArray())
        val incomplete: Set<LocalDate> = (0L until 10L).map { today.minusDays(it) }.toSet()
        val tasks: List<FetchTask> = FetchPlanner.plan(input(now = today.atTime(9, 30), fetchLog = log, nights = incomplete, incomplete = incomplete))
        val details: List<FetchTask> = tasks.filter { it.endpoint == GarminEndpoint.SLEEP_DETAIL }
        assertEquals(listOf(today, today.minusDays(1), today.minusDays(2)), details.map { it.start })
    }

    @Test
    fun `chunks split non contiguous dates and long runs`() {
        val dates: List<LocalDate> = (0L until 30L).map { today.minusDays(it) } + today.minusDays(35)
        val chunks = FetchPlanner.chunks(dates)
        assertEquals(3, chunks.size)
        assertEquals(today.minusDays(35) to today.minusDays(35), chunks[0])
        assertEquals(28, java.time.temporal.ChronoUnit.DAYS.between(chunks[1].first, chunks[1].second).toInt() + 1)
    }
}
