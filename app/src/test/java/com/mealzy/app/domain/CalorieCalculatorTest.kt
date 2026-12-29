package com.mealzy.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CalorieCalculatorTest {

    private fun target(
        gender: String, weight: Double, height: Double, age: Int, activity: String,
        goalType: String, pace: Double
    ) = CalorieCalculator.checkPace(
        gender,
        CalorieCalculator.tdee(CalorieCalculator.bmr(gender, weight, height, age), activity),
        goalType,
        pace
    )

    // Male, 80 kg, 175 cm, 30 y, Moderately Active, lose 5 kg at 0.5 kg/week
    // BMR  = 800 + 1093.75 - 150 + 5 = 1748.75
    // TDEE = 1748.75 * 1.55          = 2710.5625
    // Goal = 2710.5625 - 0.5 * 1100  = 2160.5625 -> 2161
    @Test
    fun male_loss_isRoundedAndAboveFloor() {
        assertEquals(1748.75, CalorieCalculator.bmr("Male", 80.0, 175.0, 30), 0.001)
        val r = target("Male", 80.0, 175.0, 30, "Moderately Active", CalorieCalculator.GOAL_LOSE, 0.5)
        assertEquals(2161, r.targetKcal)
        assertFalse(r.belowFloor)
    }

    // Female, 60 kg, 160 cm, 25 y, Sedentary, lose 5 kg at 0.5 kg/week
    // BMR  = 600 + 1000 - 125 - 161  = 1314
    // TDEE = 1314 * 1.2              = 1576.8
    // Goal = 1576.8 - 550            = 1026.8 -> 1027 (below 1200, NOT clamped, flagged)
    @Test
    fun female_loss_belowFloor_isNotClamped() {
        assertEquals(1314.0, CalorieCalculator.bmr("Female", 60.0, 160.0, 25), 0.001)
        val r = target("Female", 60.0, 160.0, 25, "Sedentary", CalorieCalculator.GOAL_LOSE, 0.5)
        assertEquals(1027, r.targetKcal)
        assertTrue(r.belowFloor)
    }

    // Same male as above but Sedentary, lose at 1.0 kg/week
    // TDEE = 1748.75 * 1.2 = 2098.5; Goal = 2098.5 - 1100 = 998.5 -> 999 (kept as is)
    @Test
    fun male_loss_belowFloor_isFlaggedNotClamped() {
        val r = target("Male", 80.0, 175.0, 30, "Sedentary", CalorieCalculator.GOAL_LOSE, 1.0)
        assertEquals(999, r.targetKcal)
        assertTrue(r.belowFloor)
    }

    // Female, 50 kg, 165 cm, 22 y, Lightly Active, gain 5 kg at 0.25 kg/week
    // BMR  = 500 + 1031.25 - 110 - 161 = 1260.25
    // TDEE = 1260.25 * 1.375           = 1732.84375
    // Goal = 1732.84375 + 275          = 2007.84375 -> 2008
    @Test
    fun female_gain_addsSurplus() {
        val r = target("Female", 50.0, 165.0, 22, "Lightly Active", CalorieCalculator.GOAL_GAIN, 0.25)
        assertEquals(2008, r.targetKcal)
        assertFalse(r.belowFloor)
    }

    // Older accounts have no goalType, only a target weight.
    @Test
    fun goalType_isWorkedOutFromTheOldGoalWeight() {
        assertEquals("Lose Weight", CalorieCalculator.resolveGoalType(null, 80.0, 75.0))
        assertEquals("Gain Weight", CalorieCalculator.resolveGoalType("unknown", 50.0, 55.0))
        assertEquals("Maintain Weight", CalorieCalculator.resolveGoalType(null, 60.0, 60.0))
        assertEquals("Gain Weight", CalorieCalculator.resolveGoalType("Gain Weight", 80.0, 75.0))
        assertNull(CalorieCalculator.resolveGoalType(null, 80.0, null))
    }
}
