package io.github.marshalljr.pulse.core.analytics

import io.github.marshalljr.pulse.core.analytics.Fixtures.TODAY
import io.github.marshalljr.pulse.core.model.JournalEntry
import io.github.marshalljr.pulse.core.model.JournalType
import io.github.marshalljr.pulse.core.model.Metric
import io.github.marshalljr.pulse.core.model.MetricHistory
import io.github.marshalljr.pulse.core.model.Sensitivity
import io.github.marshalljr.pulse.core.model.Signal
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.test.assertEquals
import kotlin.test.assertIs

class SignalDetectorTest {
    private val engine = DailyAnalysisEngine()
    private val detector = SignalDetector()
    private val zone = ZoneOffset.UTC

    private val normalNight: Map<Metric, Double> = Fixtures.PROTOTYPE_SPECS.mapValues { it.value.median }
    private val elevatedNight: Map<Metric, Double> = normalNight + mapOf(Metric.RESTING_HR to 62.0, Metric.NIGHT_STRESS to 31.0)
    private val veryHighHrNight: Map<Metric, Double> = normalNight + (Metric.RESTING_HR to 65.0)

    private fun analyses(
        nights: Map<LocalDate, Map<Metric, Double>>,
        sensitivity: Sensitivity = Sensitivity.BALANCED,
    ): Map<LocalDate, DailyAnalysis> {
        val history: MetricHistory = Fixtures.history(Fixtures.PROTOTYPE_SPECS, TODAY, nights = 40, overrides = nights)
        return nights.keys.associateWith { date -> engine.analyze(date, history, sensitivity, 450, 28) }
    }

    private fun evaluate(
        nights: Map<LocalDate, Map<Metric, Double>>,
        sensitivity: Sensitivity = Sensitivity.BALANCED,
        open: Signal? = null,
        journal: List<JournalEntry> = emptyList(),
    ): SignalDecision = detector.evaluate(TODAY, analyses(nights, sensitivity), open, journal, sensitivity, zone)

    @Test
    fun `a single unusual night never opens a signal`() {
        val decision = evaluate(mapOf(TODAY.minusDays(1) to normalNight, TODAY to elevatedNight))
        assertEquals(SignalDecision.None, decision)
    }

    @Test
    fun `two metrics over two consecutive nights open a signal`() {
        val decision = evaluate(mapOf(TODAY.minusDays(1) to elevatedNight, TODAY to elevatedNight))
        val open: SignalDecision.Open = assertIs(decision)
        assertEquals(setOf(Metric.RESTING_HR, Metric.NIGHT_STRESS), open.draft.metrics)
        assertEquals(4, open.draft.reasons.size)
        assertEquals(TODAY, open.draft.openedOn)
    }

    @Test
    fun `lenient sensitivity raises thresholds and needs three nights`() {
        // En mode souple, le stress à +9 (z = 1,8) reste sous le seuil relevé à 2,0.
        assertEquals(
            SignalDecision.None,
            evaluate(mapOf(TODAY.minusDays(2) to elevatedNight, TODAY.minusDays(1) to elevatedNight, TODAY to elevatedNight), Sensitivity.LENIENT),
        )
        val strongNight: Map<Metric, Double> = normalNight + mapOf(Metric.RESTING_HR to 63.0, Metric.NIGHT_STRESS to 33.0)
        val twoNights = mapOf(TODAY.minusDays(1) to strongNight, TODAY to strongNight)
        assertEquals(SignalDecision.None, evaluate(twoNights, Sensitivity.LENIENT))
        val threeNights = twoNights + (TODAY.minusDays(2) to strongNight)
        assertIs<SignalDecision.Open>(evaluate(threeNights, Sensitivity.LENIENT))
    }

    @Test
    fun `one metric unusual for three nights opens a signal in balanced mode`() {
        val twoNights = mapOf(TODAY.minusDays(1) to veryHighHrNight, TODAY to veryHighHrNight)
        assertEquals(SignalDecision.None, evaluate(twoNights))
        val threeNights = twoNights + (TODAY.minusDays(2) to veryHighHrNight)
        val open: SignalDecision.Open = assertIs(evaluate(threeNights))
        assertEquals(setOf(Metric.RESTING_HR), open.draft.metrics)
    }

    @Test
    fun `a gap in the nights breaks the streak`() {
        val nights = mapOf(TODAY.minusDays(2) to elevatedNight, TODAY to elevatedNight)
        assertEquals(SignalDecision.None, evaluate(nights))
    }

    @Test
    fun `an open signal closes after two clean nights`() {
        val open = Signal(
            id = 1, openedOn = TODAY.minusDays(3), lastSeenOn = TODAY.minusDays(2), closedOn = null,
            metrics = setOf(Metric.RESTING_HR), reasons = emptyList(), explainedBy = emptySet(), notifiedAt = null,
        )
        val decision = evaluate(mapOf(TODAY.minusDays(1) to normalNight, TODAY to normalNight), open = open)
        val close: SignalDecision.Close = assertIs(decision)
        assertEquals(TODAY, close.signal.closedOn)

        val stillFlagged = evaluate(mapOf(TODAY.minusDays(1) to normalNight, TODAY to elevatedNight), open = open)
        val update: SignalDecision.Update = assertIs(stillFlagged)
        assertEquals(TODAY, update.signal.lastSeenOn)
    }

    @Test
    fun `journal confounders from the evening before are attached as context`() {
        val alcohol = JournalEntry(1, JournalType.ALCOHOL, TODAY.minusDays(2).atTime(21, 0).toInstant(zone), null)
        val unwell = JournalEntry(2, JournalType.FEELING_UNWELL, TODAY.minusDays(2).atTime(20, 0).toInstant(zone), null)
        val sportToday = JournalEntry(3, JournalType.SPORT, TODAY.atTime(18, 0).toInstant(zone), null)
        val decision = evaluate(
            mapOf(TODAY.minusDays(1) to elevatedNight, TODAY to elevatedNight),
            journal = listOf(alcohol, unwell, sportToday),
        )
        val open: SignalDecision.Open = assertIs(decision)
        assertEquals(setOf(JournalType.ALCOHOL), open.draft.explainedBy)
    }
}
