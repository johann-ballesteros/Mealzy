package com.mealzy.app.ui.planner

import android.content.Context
import android.widget.EditText
import com.mealzy.app.R
import com.mealzy.app.domain.MealLimits
import com.mealzy.app.ui.common.formatInt

/** The typed calories, or null when they are outside the accepted range. */
internal fun EditText.kcalOrNull(): Int? = text.toString().trim().toIntOrNull()
    ?.takeIf { it in 1..MealLimits.KCAL_MAX }

internal fun Context.kcalRangeMessage(): String =
    getString(R.string.meal_kcal_range, formatInt(MealLimits.KCAL_MAX))
