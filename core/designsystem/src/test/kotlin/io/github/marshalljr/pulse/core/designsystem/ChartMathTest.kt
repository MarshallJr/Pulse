package io.github.marshalljr.pulse.core.designsystem

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ChartMathTest {

    @Test
    fun `nice scale covers the data with round ticks`() {
        val scale: ChartMath.Scale = ChartMath.niceScale(53.4, 62.7)
        assertTrue(scale.min <= 53.4 && scale.max >= 62.7)
        assertEquals(listOf(50.0, 55.0, 60.0, 65.0), scale.ticks)
    }

    @Test
    fun `flat series still gets a visible range`() {
        val scale: ChartMath.Scale = ChartMath.niceScale(96.0, 96.0)
        assertTrue(scale.min < 96.0 && scale.max > 96.0)
        assertTrue(scale.ticks.size >= 2)
    }

    @Test
    fun `sleep minutes get readable steps`() {
        assertEquals(50.0, ChartMath.niceStep(41.0))
        assertEquals(50.0, ChartMath.niceStep(23.0))
        assertEquals(0.5, ChartMath.niceStep(0.4))
    }

    @Test
    fun `nearest point follows the finger`() {
        val xs: List<Float> = listOf(0f, 50f, 100f, 150f)
        assertEquals(2, ChartMath.nearestIndex(xs, 112f))
        assertEquals(0, ChartMath.nearestIndex(xs, -30f))
        assertNull(ChartMath.nearestIndex(emptyList(), 10f))
    }
}
