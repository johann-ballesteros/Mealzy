package com.mealzy.app.domain

import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * Result of checking a chosen pace.
 * [targetKcal] is the daily target; [belowFloor] is true when it is under [floorKcal].
 * [safePace] is the fastest pace that stays at or above the floor (loss only).
 */
data class PaceCheck(
    val targetKcal: Int,
    val belowFloor: Boolean,
    val floorKcal: Int,
    val safePace: Double
)

/** Stored in Firestore. */
object Genders {
    const val MALE = "Male"
    const val FEMALE = "Female"
    val ALL = listOf(MALE, FEMALE)
}

/** Activity levels from least to most active. [label] is stored in Firestore. */
enum class ActivityLevel(val label: String, val multiplier: Double) {
    SEDENTARY("Sedentary", 1.2),
    LIGHT("Lightly Active", 1.375),
    MODERATE("Moderately Active", 1.55),
    ACTIVE("Active", 1.725),
    VERY_ACTIVE("Very Active", 1.9)
}

object CalorieCalculator {

    const val KCAL_PER_KG_WEEK = 1100.0 // ~7700 kcal per kg / 7 days
    const val FLOOR_FEMALE = 1200
    const val FLOOR_MALE = 1500

    // Allowed range for any pace, preset or custom (kg/week)
    const val PACE_MIN = 0.1
    const val PACE_MAX = 1.0
    val PACE_PRESETS = listOf(0.25, 0.5, 0.75, 1.0)

    // Values stored in Firestore as goalType
    const val GOAL_LOSE = "Lose Weight"
    const val GOAL_MAINTAIN = "Maintain Weight"
    const val GOAL_GAIN = "Gain Weight"

    val GOAL_TYPES = listOf(GOAL_LOSE, GOAL_MAINTAIN, GOAL_GAIN)

    fun needsPace(goalType: String?): Boolean = goalType == GOAL_LOSE || goalType == GOAL_GAIN

    fun floorFor(gender: String): Int = if (gender == Genders.MALE) FLOOR_MALE else FLOOR_FEMALE

    /** Mifflin-St Jeor: +5 for Male, -161 for Female. */
    fun bmr(gender: String, weightKg: Double, heightCm: Double, age: Int): Double {
        val base = 10 * weightKg + 6.25 * heightCm - 5 * age
        return base + if (gender == Genders.MALE) 5 else -161
    }

    fun tdee(bmr: Double, activityLevel: String): Double {
        val level = ActivityLevel.entries.find { it.label == activityLevel } ?: ActivityLevel.SEDENTARY
        return bmr * level.multiplier
    }

    /** Fastest weight-loss pace (kg/week) that keeps the target at or above the floor, rounded down to 2 decimals. */
    fun maxSafeLossPace(gender: String, maintenance: Double): Double {
        val raw = (maintenance - floorFor(gender)) / KCAL_PER_KG_WEEK
        return (floor(raw * 100 + 1e-9) / 100).coerceAtLeast(0.0)
    }

    /**
     * The daily target for a pace. [goalType] is one of the GOAL_* values. Loss targets are not
     * raised to the recommended minimum; belowFloor is true instead, so the user can be warned.
     */
    fun checkPace(gender: String, maintenance: Double, goalType: String, pace: Double): PaceCheck {
        val floor = floorFor(gender)
        val adjustment = pace * KCAL_PER_KG_WEEK
        return when (goalType) {
            GOAL_LOSE -> {
                val target = (maintenance - adjustment).roundToInt()
                PaceCheck(target, target < floor, floor, maxSafeLossPace(gender, maintenance))
            }
            GOAL_GAIN ->
                PaceCheck((maintenance + adjustment).roundToInt(), false, floor, pace)
            else ->
                PaceCheck(maintenance.roundToInt(), false, floor, pace)
        }
    }

    /**
     * New documents store goalType. Older ones only have goalWeight, so the type is worked out
     * from it. Returns null when neither is available.
     */
    fun resolveGoalType(goalType: String?, weight: Double?, goalWeight: Double?): String? {
        if (goalType == GOAL_LOSE || goalType == GOAL_MAINTAIN || goalType == GOAL_GAIN) return goalType
        if (weight == null || goalWeight == null) return null
        return when {
            goalWeight < weight -> GOAL_LOSE
            goalWeight > weight -> GOAL_GAIN
            else -> GOAL_MAINTAIN
        }
    }
}
