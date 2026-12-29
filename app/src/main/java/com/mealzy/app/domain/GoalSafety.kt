package com.mealzy.app.domain

import androidx.annotation.StringRes
import com.mealzy.app.R

/** Accepted profile values. Must match firebase/firestore.rules; FirestoreRulesLimitsTest checks it. */
object ProfileLimits {
    const val AGE_MIN = 10
    const val AGE_MAX = 100
    const val HEIGHT_MIN = 100
    const val HEIGHT_MAX = 250
    const val WEIGHT_MIN = 30.0
    const val WEIGHT_MAX = 250.0
    const val NAME_LENGTH = 200
}

/** Accepted meal values. Must match firebase/firestore.rules; FirestoreRulesLimitsTest checks it. */
object MealLimits {
    const val NAME_LENGTH = 500
    const val KCAL_MAX = 1_000_000
    const val MACRO_MAX = 100_000 // grams
}

/**
 * Hard limits on weight-loss goals. Unlike the 1,200 / 1,500 kcal recommendation in
 * [CalorieCalculator], which the user may confirm past, these can't be overridden.
 */
object GoalSafety {

    const val MIN_WEIGHT_LOSS_AGE = 18
    const val MIN_WEIGHT_LOSS_KCAL = 800

    /** [message] is a string resource that takes [limit] as its only argument. */
    enum class Block(@StringRes val message: Int, val limit: Int) {
        UNDER_AGE(R.string.goal_block_under_age, MIN_WEIGHT_LOSS_AGE),
        TARGET_TOO_LOW(R.string.goal_block_too_low, MIN_WEIGHT_LOSS_KCAL)
    }

    /** Why this goal can't be saved, or null when it is allowed. Only weight loss is limited. */
    fun check(goalType: String, age: Int, targetKcal: Int): Block? = when {
        goalType != CalorieCalculator.GOAL_LOSE -> null
        age < MIN_WEIGHT_LOSS_AGE -> Block.UNDER_AGE
        targetKcal < MIN_WEIGHT_LOSS_KCAL -> Block.TARGET_TOO_LOW
        else -> null
    }
}
