package com.example.simpleauthentication

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CalorieCalculatorTest {

    // Male, 80 kg, 175 cm, 30 y, Moderately Active, lose 5 kg at 0.5 kg/week
    // BMR  = 800 + 1093.75 - 150 + 5 = 1748.75
    // TDEE = 1748.75 * 1.55          = 2710.5625
    // Goal = 2710.5625 - 0.5 * 1100  = 2160.5625 -> 2161
    @Test
    fun male_loss_isRoundedAndNotClamped() {
        assertEquals(1748.75, CalorieCalculator.bmr("Male", 80.0, 175.0, 30), 0.001)
        val r = CalorieCalculator.dailyGoal("Male", 80.0, 175.0, 30, "Moderately Active", 75.0, 0.5)
        assertEquals(2161, r.kcal)
        assertFalse(r.hitFloor)
    }

    // Female, 60 kg, 160 cm, 25 y, Sedentary, lose 5 kg at 0.5 kg/week
    // BMR  = 600 + 1000 - 125 - 161  = 1314
    // TDEE = 1314 * 1.2              = 1576.8
    // Goal = 1576.8 - 550            = 1026.8 -> below 1200, clamped
    @Test
    fun female_loss_hitsFloor() {
        assertEquals(1314.0, CalorieCalculator.bmr("Female", 60.0, 160.0, 25), 0.001)
        val r = CalorieCalculator.dailyGoal("Female", 60.0, 160.0, 25, "Sedentary", 55.0, 0.5)
        assertEquals(1200, r.kcal)
        assertTrue(r.hitFloor)
    }

    // Female, 50 kg, 165 cm, 22 y, Lightly Active, gain 5 kg at 0.25 kg/week
    // BMR  = 500 + 1031.25 - 110 - 161 = 1260.25
    // TDEE = 1260.25 * 1.375           = 1732.84375
    // Goal = 1732.84375 + 275          = 2007.84375 -> 2008
    @Test
    fun female_gain_addsSurplus() {
        val r = CalorieCalculator.dailyGoal("Female", 50.0, 165.0, 22, "Lightly Active", 55.0, 0.25)
        assertEquals(2008, r.kcal)
        assertFalse(r.hitFloor)
    }
}