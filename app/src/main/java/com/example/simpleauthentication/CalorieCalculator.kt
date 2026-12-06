package com.example.simpleauthentication

import kotlin.math.roundToInt

data class DailyGoalResult(val kcal: Int, val hitFloor: Boolean)

object CalorieCalculator {

    private const val KCAL_PER_KG_WEEK = 1100.0 // ~7700 kcal per kg / 7 days
    private const val FLOOR_FEMALE = 1200
    private const val FLOOR_MALE = 1500

    /** Mifflin-St Jeor: +5 for Male, -161 for Female. */
    fun bmr(gender: String, weightKg: Double, heightCm: Double, age: Int): Double {
        val base = 10 * weightKg + 6.25 * heightCm - 5 * age
        return base + if (gender == "Male") 5 else -161
    }

    fun tdee(bmr: Double, activityLevel: String): Double {
        val multiplier = when (activityLevel) {
            "Sedentary" -> 1.2
            "Lightly Active" -> 1.375
            "Moderately Active" -> 1.55
            "Active" -> 1.725
            "Very Active" -> 1.9
            else -> 1.2
        }
        return bmr * multiplier
    }

    /**
     * Loss: tdee - weeklySpeed * 1100, clamped to the gender floor (hitFloor = true if clamped).
     * Gain: tdee + weeklySpeed * 1100. Same weight: tdee. Rounded to the nearest int.
     */
    fun dailyGoal(
        gender: String,
        weightKg: Double,
        heightCm: Double,
        age: Int,
        activityLevel: String,
        goalWeightKg: Double,
        weeklySpeed: Double
    ): DailyGoalResult {
        val maintenance = tdee(bmr(gender, weightKg, heightCm, age), activityLevel)
        val adjustment = weeklySpeed * KCAL_PER_KG_WEEK

        return when {
            goalWeightKg < weightKg -> {
                val target = (maintenance - adjustment).roundToInt()
                val floor = if (gender == "Male") FLOOR_MALE else FLOOR_FEMALE
                if (target < floor) DailyGoalResult(floor, true)
                else DailyGoalResult(target, false)
            }
            goalWeightKg > weightKg ->
                DailyGoalResult((maintenance + adjustment).roundToInt(), false)
            else ->
                DailyGoalResult(maintenance.roundToInt(), false)
        }
    }
}