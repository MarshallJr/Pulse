package io.github.marshalljr.pulse.core.analytics

import io.github.marshalljr.pulse.core.analytics.Fixtures.TODAY
import io.github.marshalljr.pulse.core.model.Metric
import io.github.marshalljr.pulse.core.model.MetricHistory
import io.github.marshalljr.pulse.core.model.Sensitivity
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class RecoveryScoreTest {
    private val engine = DailyAnalysisEngine()

    private fun analyze(history: MetricHistory, sleepNeed: Int = 450): DailyAnalysis =
        engine.analyze(TODAY, history, Sensitivity.BALANCED, sleepNeed, windowDays = 28)

    @Test
    fun `a night exactly at the baseline scores the neutral value`() {
        val night: Map<Metric, Double> = Fixtures.PROTOTYPE_SPECS.mapValues { it.value.median }
        val history: MetricHistory = Fixtures.history(Fixtures.PROTOTYPE_SPECS, TODAY, overrides = mapOf(TODAY to night))
        val score: RecoveryScore.Available = assertIs(analyze(history).score)
        assertEquals(70, score.value)
        assertEquals(RecoveryLabel.CORRECT, score.label)
        assertFalse(score.isProvisional)
        assertEquals(1.0, score.confidence, 1e-9)
    }

    @Test
    fun `the prototype night is below the baseline everywhere so it cannot score 72`() {
        val history: MetricHistory = Fixtures.history(
            Fixtures.PROTOTYPE_SPECS, TODAY, overrides = mapOf(TODAY to Fixtures.PROTOTYPE_NIGHT),
        )
        val analysis: DailyAnalysis = analyze(history)
        val score: RecoveryScore.Available = assertIs(analysis.score)
        assertTrue(score.value in 50..56, "score = ${score.value}")
        assertEquals(RecoveryLabel.REDUCED, score.label)
        assertEquals(MetricStatus.WATCH, analysis.assessments.getValue(Metric.RESTING_HR).status)
        assertEquals(MetricStatus.WATCH, analysis.assessments.getValue(Metric.NIGHT_STRESS).status)
        assertEquals(MetricStatus.USUAL, analysis.assessments.getValue(Metric.SLEEP_DURATION).status)
    }

    @Test
    fun `sleep below the need caps the duration sub score`() {
        val specs = Fixtures.PROTOTYPE_SPECS + (Metric.SLEEP_DURATION to Fixtures.Spec(360.0, 30.0))
        val night: Map<Metric, Double> = specs.mapValues { it.value.median }
        val history: MetricHistory = Fixtures.history(specs, TODAY, overrides = mapOf(TODAY to night))
        val score: RecoveryScore.Available = assertIs(analyze(history, sleepNeed = 450).score)
        val sleep: ScoreComponent = score.components.single { it.metric == Metric.SLEEP_DURATION }
        assertEquals(56.0, sleep.subScore, 1e-9)
    }

    @Test
    fun `calibration state before seven nights`() {
        val history: MetricHistory = Fixtures.history(
            Fixtures.PROTOTYPE_SPECS, TODAY, nights = 4, overrides = mapOf(TODAY to Fixtures.PROTOTYPE_NIGHT),
        )
        val score: RecoveryScore.Calibrating = assertIs(analyze(history).score)
        assertEquals(4, score.nightsAvailable)
    }

    @Test
    fun `provisional score between seven and thirteen nights`() {
        val history: MetricHistory = Fixtures.history(
            Fixtures.PROTOTYPE_SPECS, TODAY, nights = 10, overrides = mapOf(TODAY to Fixtures.PROTOTYPE_NIGHT),
        )
        val score: RecoveryScore.Available = assertIs(analyze(history).score)
        assertTrue(score.isProvisional)
    }

    @Test
    fun `partial nights are not scored`() {
        val partial: Map<Metric, Double> = mapOf(Metric.NIGHT_RESPIRATION to 16.0, Metric.NIGHT_STRESS to 20.0)
        val history: MetricHistory = Fixtures.history(Fixtures.PROTOTYPE_SPECS, TODAY, overrides = mapOf(TODAY to partial))
        assertIs<RecoveryScore.Unavailable>(analyze(history).score)
    }
}
