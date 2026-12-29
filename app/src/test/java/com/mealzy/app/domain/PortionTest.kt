package com.mealzy.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PortionTest {

    @Test
    fun gramsScaleFrom100AndMultiplyByCount() {
        val portion = Portion(Portion.Unit.GRAMS, 150.0, count = 2)
        assertEquals(390, portion.kcal(130))
        assertEquals("Rice (150 g) × 2", portion.label("Rice"))
        assertEquals("Rice (62.5 g)", portion.copy(amount = 62.5, count = 1).label("Rice"))
    }

    @Test
    fun servingsMultiplyTheBase() {
        val portion = Portion(Portion.Unit.SERVINGS, 1.5)
        assertEquals(375, portion.kcal(250))
        assertEquals("Adobo × 1.5", portion.label("Adobo"))
        assertEquals("Adobo", portion.copy(amount = 1.0).label("Adobo"))
    }

    @Test
    fun amountsOutsideTheRangeAreInvalid() {
        assertTrue(Portion(Portion.Unit.SERVINGS, 0.25).isValid)
        assertFalse(Portion(Portion.Unit.SERVINGS, 0.2).isValid)
        assertFalse(Portion(Portion.Unit.GRAMS, 5001.0).isValid)
        assertFalse(Portion(Portion.Unit.GRAMS, Double.NaN).isValid)
        assertFalse(Portion(Portion.Unit.GRAMS, 100.0, count = 21).isValid)
    }
}
