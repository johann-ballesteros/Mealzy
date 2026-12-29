package com.mealzy.app.domain

import com.mealzy.app.data.consumedTotal
import com.mealzy.app.meal
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MacrosTest {

    private val today = LocalDate.of(2026, 3, 10)
    private val rice = Macros(protein = 2.7, carbs = 28.2, fat = 0.3)

    @Test
    fun portionsScaleTheMacros() {
        assertEquals(Macros(8.1, 84.6, 0.9), Portion(Portion.Unit.GRAMS, 150.0, count = 2).macros(rice))
        assertEquals(Macros(1.35, 14.1, 0.15), Portion(Portion.Unit.SERVINGS, 0.5).macros(rice))
        assertNull(Portion(Portion.Unit.GRAMS, 150.0).macros(null))
    }

    @Test
    fun changingTheCaloriesScalesTheMacros() {
        val meal = meal("a", today, 200, macros = Macros(10.0, 20.0, 5.0))
        assertEquals(Macros(15.0, 30.0, 7.5), meal.macrosFor(300))
        assertEquals(meal.macros, meal.macrosFor(200))
        assertNull(meal("b", today, 200).macrosFor(300))
        assertEquals(MealLimits.MACRO_MAX.toDouble(), meal.copy(kcal = 1).macrosFor(1_000_000)!!.carbs, 0.0)
    }

    @Test
    fun correctingAMistypedCalorieValueGivesTheOldMacrosBack() {
        val meal = meal("a", today, 350, macros = Macros(25.0, 31.0, 9.2))
        val typo = meal.copy(kcal = 1, macros = meal.macrosFor(1))
        val fixed = typo.macrosFor(350)!!
        assertEquals(25.0, fixed.protein, 0.01)
        assertEquals(31.0, fixed.carbs, 0.01)
        assertEquals(9.2, fixed.fat, 0.01)
    }

    @Test
    fun totalsCountOnlyConsumedMealsWithData() {
        val total = listOf(
            meal("a", today, 200, consumed = true, macros = Macros(10.0, 20.0, 5.0)),
            meal("b", today, 300, consumed = true, macros = Macros(1.5, 2.0, 0.0)),
            meal("c", today, 400, consumed = true),
            meal("d", today, 500, macros = Macros(99.0, 99.0, 99.0))
        ).consumedTotal()
        assertEquals(900, total.kcal)
        assertEquals(Macros(11.5, 22.0, 5.0), total.macros)
        assertEquals(2, total.mealsWithMacros)
        assertNull(listOf(meal("c", today, 400, consumed = true)).consumedTotal().macros)
    }
}
