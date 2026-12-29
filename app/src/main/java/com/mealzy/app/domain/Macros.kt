package com.mealzy.app.domain

import kotlin.math.roundToLong

/** Grams of each macronutrient. A food without complete data has no [Macros] at all, never zeros. */
data class Macros(val protein: Double, val carbs: Double, val fat: Double) {

    operator fun plus(other: Macros) =
        Macros(protein + other.protein, carbs + other.carbs, fat + other.fat)

    /**
     * Kept inside what Firestore accepts. Almost exact, so that undoing a change of the calories gives
     * the old grams back; only the screens round to 0.1 g.
     */
    operator fun times(factor: Double) =
        Macros(scaled(protein, factor), scaled(carbs, factor), scaled(fat, factor))

    private fun scaled(grams: Double, factor: Double) =
        (grams * factor).coerceAtMost(MealLimits.MACRO_MAX.toDouble()).let { (it * 1e6).roundToLong() / 1e6 }
}
