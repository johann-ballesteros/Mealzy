package com.mealzy.app.data

import com.google.firebase.Timestamp
import com.mealzy.app.domain.Macros

object MealStatus {
    const val PLANNED = "planned"
    const val CONSUMED = "consumed"
}

/** The meal types in the order they are shown. Also the values stored in Firestore. */
object MealTypes {
    const val BREAKFAST = "Breakfast"
    const val LUNCH = "Lunch"
    const val DINNER = "Dinner"
    const val SNACKS = "Snacks"
    val ALL = listOf(BREAKFAST, LUNCH, DINNER, SNACKS)
}

data class Meal(
    val id: String = "",
    val date: String,          // "yyyy-MM-dd"
    val mealType: String,      // one of MealTypes
    val name: String,
    val kcal: Int,
    val createdAt: Timestamp = Timestamp.now(),
    val status: String = MealStatus.CONSUMED,
    /** Null for foods without data and for meals saved before macros existed. */
    val macros: Macros? = null
) {
    val isConsumed: Boolean get() = status == MealStatus.CONSUMED

    /** The macros of the same food when its calories are changed to [newKcal]: more food, more of each. */
    fun macrosFor(newKcal: Int): Macros? =
        if (newKcal == kcal || kcal <= 0) macros else macros?.times(newKcal.toDouble() / kcal)
}

/** What counts toward the daily goal: only consumed meals, never planned ones. */
data class ConsumedTotal(
    val kcal: Int,
    val mealCount: Int,
    /** The sum over the [mealsWithMacros] meals that have data. Null when none has. */
    val macros: Macros?,
    val mealsWithMacros: Int
)

fun List<Meal>.consumedTotal(): ConsumedTotal {
    val eaten = filter { it.isConsumed }
    val known = eaten.mapNotNull { it.macros }
    return ConsumedTotal(
        eaten.sumOf { it.kcal }, eaten.size, known.reduceOrNull(Macros::plus), known.size
    )
}
