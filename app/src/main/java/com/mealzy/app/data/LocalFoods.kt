package com.mealzy.app.data

import com.mealzy.app.domain.Macros
import com.mealzy.app.domain.Portion

/** [kcal] and [macros] are per serving or per 100 g, depending on [unit]. */
data class FoodItem(
    val name: String,
    val kcal: Int,
    val unit: Portion.Unit = Portion.Unit.SERVINGS,
    val macros: Macros? = null
)

/** Common foods that work without internet. */
object LocalFoods {

    // Approximate kcal per the serving shown in the name.
    private val foods = listOf(
        FoodItem("Chicken Adobo (1 serving)", 330),
        FoodItem("Pork Adobo (1 serving)", 420),
        FoodItem("Sinigang na Baboy (1 bowl)", 260),
        FoodItem("Sinigang na Hipon (1 bowl)", 180),
        FoodItem("Tinola (1 bowl)", 200),
        FoodItem("Kare-Kare (1 serving)", 450),
        FoodItem("Lechon Kawali (1 serving)", 500),
        FoodItem("Tapsilog (1 plate)", 650),
        FoodItem("Tocilog (1 plate)", 700),
        FoodItem("Longsilog (1 plate)", 720),
        FoodItem("Pancit Canton (1 cup)", 300),
        FoodItem("Lumpiang Shanghai (3 pcs)", 210),
        FoodItem("Fried Galunggong (1 pc)", 160),
        FoodItem("Steamed Rice (1 cup)", 205),
        FoodItem("Garlic Fried Rice (1 cup)", 290),
        FoodItem("Pandesal (1 pc)", 90),
        FoodItem("Fried Egg (1 pc)", 90),
        FoodItem("Boiled Egg (1 pc)", 78),
        FoodItem("Banana (1 medium)", 105),
        FoodItem("Apple (1 medium)", 95),
        FoodItem("Mango (1 cup sliced)", 100),
        FoodItem("Chicken Salad (1 bowl)", 250),
        FoodItem("Vegetable Bowl (1 bowl)", 180),
        FoodItem("Grilled Chicken Breast (100 g)", 165),
        FoodItem("Oatmeal (1 cup cooked)", 160),
        FoodItem("Whole Wheat Bread (1 slice)", 80),
        FoodItem("Greek Yogurt (1 cup)", 130),
        FoodItem("Milk (1 glass)", 150),
        FoodItem("Halo-Halo (1 glass)", 350),
        FoodItem("Turon (1 pc)", 230)
    )

    /** Case-insensitive contains-match. A blank query returns the full list. */
    fun search(query: String): List<FoodItem> {
        val q = query.trim()
        if (q.isEmpty()) return foods
        return foods.filter { it.name.contains(q, ignoreCase = true) }
    }
}
