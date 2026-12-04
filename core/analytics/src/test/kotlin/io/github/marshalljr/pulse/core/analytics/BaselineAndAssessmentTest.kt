package io.github.marshalljr.pulse.core.analytics

import io.github.marshalljr.pulse.core.analytics.Fixtures.TODAY
import io.github.marshalljr.pulse.core.model.Metric
import io.github.marshalljr.pulse.core.model.MetricHistory
import io.github.marshalljr.pulse.core.model.MetricValue
import io.github.marshalljr.pulse.core.model.Sensitivity
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BaselineAndAssessmentTest {
    private val calculator = BaselineCalculator()
    private val assessor = MetricAssessor()

    @Test
    fun `median and MAD are robust to an extreme night`() {
        val values: List<Double> = listOf(55.0, 56.0, 56.0, 57.0, 90.0)
        assertEquals(56.0, RobustStats.median(values))
        assertEquals(1.0, RobustStats.mad(values))
        assertEquals(56.5, RobustStats.median(listOf(56.0, 57.0)))
    }

    @Test
    fun `baseline ignores the target date and excluded nights`() {
        val history: MetricHistory = Fixtures.history(
            specs = mapOf(Metric.RESTING_HR to Fixtures.Spec(56.0, 3.0)),
            until = TODAY.plusDays(1),
            overrides = mapOf(TODAY to mapOf(Metric.RESTING_HR to 90.0)),
        )
        val baseline: Baseline = assertNotNull(calculator.compute(history, Metric.RESTING_HR, TODAY, 28))
        assertEquals(56.0, baseline.median, 1e-9)
        assertEquals(3.0, baseline.scale, 1e-9)
        assertEquals(27, baseline.sampleSize)

        val excluded = setOf(TODAY.minusDays(1), TODAY.minusDays(2))
        val withExclusions: Baseline = assertNotNull(calculator.compute(history, Metric.RESTING_HR, TODAY, 28, excluded))
        assertEquals(25, withExclusions.sampleSize)
    }

    @Test
    fun `baseline needs seven nights and flags fewer than fourteen as provisional`() {
        val sixNights: MetricHistory = Fixtures.history(mapOf(Metric.RESTING_HR to Fixtures.Spec(56.0, 3.0)), TODAY, nights = 6)
        assertNull(calculator.compute(sixNights, Metric.RESTING_HR, TODAY, 28))

        val tenNights: MetricHistory = Fixtures.history(mapOf(Metric.RESTING_HR to Fixtures.Spec(56.0, 3.0)), TODAY, nights = 10)
        assertTrue(assertNotNull(calculator.compute(tenNights, Metric.RESTING_HR, TODAY, 28)).isProvisional)
    }

    @Test
    fun `sigma floor prevents a very regular baseline from exaggerating small deviations`() {
        val flat: MetricHistory = MetricHistory.of((1..20).map { MetricValue(TODAY.minusDays(it.toLong()), Metric.RESTING_HR, 55.0) })
        val baseline: Baseline = assertNotNull(calculator.compute(flat, Metric.RESTING_HR, TODAY, 28))
        assertEquals(1.5, baseline.scale)
        // +2 bpm : z = 1,33 et sous l'écart minimal de 3 bpm → habituel.
        assertEquals(MetricStatus.USUAL, assessor.assess(Metric.RESTING_HR, 57.0, baseline, Sensitivity.BALANCED).status)
    }

    @Test
    fun `statuses follow z and absolute thresholds in the concerning direction`() {
        val hr = Baseline(Metric.RESTING_HR, median = 56.0, scale = 3.0, sampleSize = 28, windowDays = 28)
        assertEquals(MetricStatus.WATCH, assessor.assess(Metric.RESTING_HR, 62.0, hr, Sensitivity.BALANCED).status)
        assertEquals(MetricStatus.UNUSUAL, assessor.assess(Metric.RESTING_HR, 65.0, hr, Sensitivity.BALANCED).status)
        // Une FC plus basse que d'habitude n'est jamais préoccupante.
        assertEquals(MetricStatus.USUAL, assessor.assess(Metric.RESTING_HR, 48.0, hr, Sensitivity.BALANCED).status)

        val spo2 = Baseline(Metric.NIGHT_SPO2, median = 97.0, scale = 1.0, sampleSize = 28, windowDays = 28)
        assertEquals(MetricStatus.USUAL, assessor.assess(Metric.NIGHT_SPO2, 96.0, spo2, Sensitivity.BALANCED).status)
        assertEquals(MetricStatus.UNUSUAL, assessor.assess(Metric.NIGHT_SPO2, 93.0, spo2, Sensitivity.BALANCED).status)
    }

    @Test
    fun `sensitivity shifts the statistical threshold`() {
        val hr = Baseline(Metric.RESTING_HR, median = 56.0, scale = 3.0, sampleSize = 28, windowDays = 28)
        // +4,5 bpm : z = 1,5.
        assertEquals(MetricStatus.WATCH, assessor.assess(Metric.RESTING_HR, 60.5, hr, Sensitivity.BALANCED).status)
        assertEquals(MetricStatus.USUAL, assessor.assess(Metric.RESTING_HR, 60.5, hr, Sensitivity.LENIENT).status)
        assertEquals(MetricStatus.WATCH, assessor.assess(Metric.RESTING_HR, 59.5, hr, Sensitivity.SENSITIVE).status)
    }

    @Test
    fun `informational metrics and missing data`() {
        val steps = Baseline(Metric.STEPS, median = 8000.0, scale = 1500.0, sampleSize = 28, windowDays = 28)
        assertEquals(MetricStatus.USUAL, assessor.assess(Metric.STEPS, 500.0, steps, Sensitivity.SENSITIVE).status)
        assertEquals(MetricStatus.NO_DATA, assessor.assess(Metric.RESTING_HR, null, null, Sensitivity.BALANCED).status)
        assertEquals(MetricStatus.CALIBRATING, assessor.assess(Metric.RESTING_HR, 60.0, null, Sensitivity.BALANCED).status)
    }
}
