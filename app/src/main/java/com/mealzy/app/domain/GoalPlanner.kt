package com.mealzy.app.domain

import kotlin.math.roundToInt

data class BodyProfile(
    val gender: String,
    val age: Int,
    val heightCm: Double,
    val weightKg: Double,
    val activityLevel: String
)

/** Everything a chosen goal means for one person. Built by [GoalPlanner]. */
data class GoalPlan(
    val body: BodyProfile,
    val goalType: String,
    val weeklySpeed: Double,
    val maintenanceKcal: Int,
    val targetKcal: Int,
    /** The target is under [floorKcal], the recommended minimum. Allowed after a confirmation. */
    val belowFloor: Boolean,
    val floorKcal: Int,
    /** The fastest pace that stays at or above [floorKcal]. Only meaningful for weight loss. */
    val safePace: Double,
    /** Why this goal can't be used at all, or null when it can. */
    val block: GoalSafety.Block?
)

/** The one place where measurements and a goal become a calorie target. */
object GoalPlanner {

    fun plan(body: BodyProfile, goalType: String, pace: Double): GoalPlan {
        val maintenance = CalorieCalculator.tdee(
            CalorieCalculator.bmr(body.gender, body.weightKg, body.heightCm, body.age),
            body.activityLevel
        )
        val speed = if (CalorieCalculator.needsPace(goalType)) pace else 0.0
        val check = CalorieCalculator.checkPace(body.gender, maintenance, goalType, speed)
        return GoalPlan(
            body = body,
            goalType = goalType,
            weeklySpeed = speed,
            maintenanceKcal = maintenance.roundToInt(),
            targetKcal = check.targetKcal,
            belowFloor = check.belowFloor,
            floorKcal = check.floorKcal,
            safePace = check.safePace,
            block = GoalSafety.check(goalType, body.age, check.targetKcal)
        )
    }

    /** The pace typed by the user, or null when it is not a number in the allowed range. */
    fun parsePace(text: String): Double? = text.toDecimalOrNull()
        ?.takeIf { it in CalorieCalculator.PACE_MIN..CalorieCalculator.PACE_MAX }
}
