package com.example.simpleauthentication

import android.graphics.drawable.Drawable
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.View
import android.widget.Button
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat

/**
 * Draws meals grouped by Breakfast / Lunch / Dinner / Snacks into [container].
 * manage = true  -> Edit + Delete buttons (Plan page)
 * manage = false -> Consume button (Home page)
 *
 * [onItemClick] makes the whole card tappable (used by the Home page).
 * [highlightId] outlines one meal's card (used when arriving from Home).
 */
class PlanAdapter(
    private val container: LinearLayout,
    private val manage: Boolean,
    private val onConsume: (Meal) -> Unit = {},
    private val onEdit: (Meal) -> Unit = {},
    private val onDelete: (Meal) -> Unit = {},
    private val onCannotConsume: (Meal) -> Unit = {},
    private val onItemClick: ((Meal) -> Unit)? = null
) {

    private val types = listOf("Breakfast", "Lunch", "Dinner", "Snacks")
    private val icons = mapOf(
        "Breakfast" to "🍳", "Lunch" to "🥗", "Dinner" to "🍲", "Snacks" to "🍎"
    )

    var highlightId: String? = null
    private val rowsById = HashMap<String, View>()

    /** The card currently drawn for [id], or null if that meal is not in the list. */
    fun viewFor(id: String): View? = rowsById[id]

    /** consumeEnabled = false greys out Consume (e.g. future dates). */
    fun submit(meals: List<Meal>, consumeEnabled: Boolean = true) {
        container.removeAllViews()
        rowsById.clear()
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
                rowsById[meal.id] = row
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

        val consumedTag =
            if (manage && meal.status == MealStatus.CONSUMED) " · Consumed ✓" else ""
        kcal.text = "${"%,d".format(meal.kcal)} kcal$consumedTag"

        if (meal.id == highlightId) {
            row.setBackgroundResource(R.drawable.bg_option_selected)
        }

        val clickHandler = onItemClick
        if (clickHandler != null) {
            row.isClickable = true
            row.isFocusable = true
            row.foreground = selectableForeground(row)
            row.setOnClickListener { clickHandler(meal) }
        }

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
                // Stays tappable on other days so it can explain why it can't be used.
                consume.isEnabled = true
                consume.alpha = if (consumeEnabled) 1f else 0.5f
                consume.setOnClickListener {
                    if (!consumeEnabled) {
                        onCannotConsume(meal)
                        return@setOnClickListener
                    }
                    consume.isEnabled = false // blocks double taps right away
                    onConsume(meal)
                }
            }
        }
    }

    private fun selectableForeground(view: View): Drawable? {
        val tv = TypedValue()
        view.context.theme.resolveAttribute(android.R.attr.selectableItemBackground, tv, true)
        return ContextCompat.getDrawable(view.context, tv.resourceId)
    }
}