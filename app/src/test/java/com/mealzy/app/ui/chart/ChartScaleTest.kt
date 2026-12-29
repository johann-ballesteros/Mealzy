package com.mealzy.app.ui.chart

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChartScaleTest {

    @Test
    fun ticksAreRoundAndCoverTheData() {
        assertEquals(listOf(0.0, 1000.0, 2000.0, 3000.0), chartTicks(0.0, 2100.0))
        assertEquals(listOf(57.0, 57.5, 58.0, 58.5), chartTicks(57.2, 58.4))
        assertEquals(listOf(0.0, 1000.0), chartTicks(0.0, 1000.0, intervals = 1))
    }

    @Test
    fun aSingleValueStillGetsAnAxis() {
        for (value in listOf(0.0, 58.5, 250.0)) {
            val ticks = chartTicks(value, value)
            assertTrue(ticks.size >= 2 && ticks.first() <= value && ticks.last() >= value)
        }
    }
}
