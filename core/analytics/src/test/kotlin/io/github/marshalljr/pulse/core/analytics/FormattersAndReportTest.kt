package io.github.marshalljr.pulse.core.analytics

import io.github.marshalljr.pulse.core.analytics.Fixtures.TODAY
import io.github.marshalljr.pulse.core.model.Metric
import io.github.marshalljr.pulse.core.model.MetricHistory
import io.github.marshalljr.pulse.core.model.MetricValue
import io.github.marshalljr.pulse.core.model.Sensitivity
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FormattersAndReportTest {

    @Test
    fun `french formatting`() {
        assertEquals("7 h 18", Formatters.duration(438.0))
        assertEquals("45 min", Formatters.duration(45.0))
        assertEquals("16,8", Formatters.value(Metric.NIGHT_RESPIRATION, 16.8))
        assertEquals("+6 bpm", Formatters.delta(Metric.RESTING_HR, 6.0))
        assertEquals("−22 min", Formatters.delta(Metric.SLEEP_DURATION, -22.0))
        assertEquals("+9 pts", Formatters.delta(Metric.NIGHT_STRESS, 9.0))
        assertEquals("−1 pt", Formatters.delta(Metric.NIGHT_SPO2, -1.0))
        assertEquals("96 %", Formatters.valueWithUnit(Metric.NIGHT_SPO2, 96.0))
    }

    @Test
    fun `sleep debt is measured against the need, not the baseline`() {
        val history: MetricHistory = MetricHistory.of(
            (0 until 7).map { MetricValue(TODAY.minusDays(it.toLong()), Metric.SLEEP_DURATION, 400.0) },
        )
        val debt: SleepDebt.Result = SleepDebt.compute(history, TODAY, needMinutes = 450)
        assertEquals(350.0, debt.debtMinutes, 1e-9)
        assertEquals(7, debt.nightsCounted)
    }

    @Test
    fun `morning summary names the deviating metric`() {
        val night: Map<Metric, Double> = Fixtures.PROTOTYPE_SPECS.mapValues { it.value.median } + (Metric.RESTING_HR to 62.0)
        val history: MetricHistory = Fixtures.history(Fixtures.PROTOTYPE_SPECS, TODAY, overrides = mapOf(TODAY to night))
        val analysis: DailyAnalysis = DailyAnalysisEngine().analyze(TODAY, history, Sensitivity.BALANCED, 450, 28)
        val summary: String = ReportComposer.morningSummary(analysis, openSignal = null)
        assertTrue(summary.startsWith("FC au repos est au-dessus de ta base (+6 bpm)"), summary)

        val report: EveningReport = ReportComposer.eveningReport(analysis, steps = 8460.0, intensityMinutes = 32.0, openSignal = null)
        assertTrue(report.unusual.contains("FC au repos : +6 bpm"), report.unusual)
        assertTrue(report.normal.contains("8 460 pas"), report.normal)
    }
}
