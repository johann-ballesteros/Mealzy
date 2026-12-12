package com.example.simpleauthentication

import android.view.LayoutInflater
import android.view.View
import android.widget.Button
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Draws meals grouped by Breakfast / Lunch / Dinner / Snacks into [container].
 * manage = true  -> Edit + Delete buttons (Plan page)
 * manage = false -> Consume button (Home page)
 */
class PlanAdapter(
    private val container: LinearLayout,
    private val manage: Boolean,
    private val onConsume: (Meal) -> Unit = {},
    private val onEdit: (Meal) -> Unit = {},
    private val onDelete: (Meal) -> Unit = {}
) {

    private val types = listOf("Breakfast", "Lunch", "Dinner", "Snacks")
    private val icons = mapOf(
        "Breakfast" to "🍳", "Lunch" to "🥗", "Dinner" to "🍲", "Snacks" to "🍎"
    )

    /** consumeEnabled = false greys out Consume (e.g. future dates). */
    fun submit(meals: List<Meal>, consumeEnabled: Boolean = true) {
        container.removeAllViews()
        val inflater = LayoutInflater.from(container.context)

        for (type in types) {
            val group = meals.filter { it.mealType == type }
            if (group.isEmpty()) continue

            val header = inflater.inflate(R.layout.item_plan_header, container, false) as TextView
            header.text = "${icons[type].orEmpty()} $type"
            container.addView(header)

            for (meal in group) {
                val row = inflater.inflate(R.layout.item_plan_meal, container, false)
                bindItem(row, meal, consumeEnabled)
                container.addView(row)
            }
        }
    }

    private fun bindItem(row: View, meal: Meal, consumeEnabled: Boolean) {
        val icon = row.findViewById<TextView>(R.id.tvPlanIcon)
        val name = row.findViewById<TextView>(R.id.tvPlanName)
        val kcal = row.findViewById<TextView>(R.id.tvPlanKcal)
        val consume = row.findViewById<Button>(R.id.btnPlanConsume)
        val edit = row.findViewById<ImageButton>(R.id.btnPlanEdit)
        val delete = row.findViewById<ImageButton>(R.id.btnPlanDelete)

        icon.text = FoodIcons.emojiFor(meal.name)
        name.text = meal.name
        kcal.text = "${"%,d".format(meal.kcal)} kcal"

        if (manage) {
            consume.visibility = View.GONE
            edit.visibility = View.VISIBLE
            delete.visibility = View.VISIBLE
            edit.setOnClickListener { onEdit(meal) }
            delete.setOnClickListener { onDelete(meal) }
        } else {
            edit.visibility = View.GONE
            delete.visibility = View.GONE
            consume.visibility = View.VISIBLE

            if (meal.status == MealStatus.CONSUMED) {
                consume.text = "Consumed ✓"
                consume.isEnabled = false
            } else {
                consume.text = "Consume"
                consume.isEnabled = consumeEnabled
                consume.setOnClickListener {
                    consume.isEnabled = false // blocks double taps right away
                    onConsume(meal)
                }
            }
        }
    }
}