package com.mealzy.app.ui.common

import android.graphics.drawable.Drawable
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Button
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.view.children
import androidx.core.view.isVisible
import com.mealzy.app.R
import com.mealzy.app.data.Meal
import com.mealzy.app.data.MealTypes
import java.time.LocalDate

/**
 * Draws meals grouped by Breakfast / Lunch / Dinner / Snacks into [container].
 * manage = true  -> Edit + Delete buttons (Plan page)
 * manage = false -> Consume button (Home page)
 *
 * [onItemClick] makes the whole card tappable (used by the Home page).
 * [highlightId] outlines one meal's card (used when arriving from Home).
 */
class MealListView(
    private val container: LinearLayout,
    private val manage: Boolean,
    private val onConsume: (Meal) -> Unit = {},
    private val onEdit: (Meal) -> Unit = {},
    private val onDelete: (Meal) -> Unit = {},
    private val onCannotConsume: (Meal) -> Unit = {},
    private val onItemClick: ((Meal) -> Unit)? = null
) {

    private val icons = mapOf(
        MealTypes.BREAKFAST to "🍳", MealTypes.LUNCH to "🥗", MealTypes.DINNER to "🍲", MealTypes.SNACKS to "🍎"
    )

    var highlightId: String? = null
    private val headers = HashMap<String, TextView>()
    private val rowsById = HashMap<String, View>()
    private var shown: List<Meal>? = null

    /** The card currently drawn for [id], or null if that meal is not in the list. */
    fun viewFor(id: String): View? = rowsById[id]

    /**
     * Shows the meals of [day]. Each meal keeps its card while it is in the list, so cards can glide
     * to their new places. consumeEnabled = false greys out Consume (e.g. future dates).
     */
    fun submit(day: LocalDate, meals: List<Meal>, consumeEnabled: Boolean = true) {
        val newDay = Motion.slideToDay(container, day)
        if (!newDay && shown != meals) Motion.animateChanges(container.parent as ViewGroup)
        shown = meals

        val views = ArrayList<View>()
        for (type in MealTypes.ALL) {
            val group = meals.filter { it.mealType == type }
            if (group.isEmpty()) continue
            views += headers.getOrPut(type) { newHeader(type) }
            for (meal in group) {
                val row = rowsById.getOrPut(meal.id) { inflate(R.layout.item_plan_meal) }
                bindItem(row, meal, consumeEnabled)
                views += row
            }
        }
        arrange(views)
    }

    private fun inflate(layout: Int): View =
        LayoutInflater.from(container.context).inflate(layout, container, false)

    private fun newHeader(type: String) = (inflate(R.layout.item_plan_header) as TextView).apply {
        text = "${icons[type].orEmpty()} $type"
        contentDescription = type
    }

    /** Makes the container hold exactly [views], touching only what changed. */
    private fun arrange(views: List<View>) {
        val focus = focusedButton()
        val keep = views.toSet()
        // Forgotten, not reused: a removed card may still be fading out.
        headers.values.retainAll(keep)
        rowsById.values.retainAll(keep)
        container.children.filter { it !in keep }.toList().forEach(container::removeView)
        views.forEachIndexed { i, view ->
            if (container.getChildAt(i) === view) return@forEachIndexed
            container.removeView(view)
            container.addView(view, i)
        }
        focus?.let(::restoreFocus)
    }

    private class Focus(val mealId: String, val viewId: Int, val spoken: Boolean)

    /** Where a screen reader or keyboard is in this list, so that a change doesn't lose the place. */
    private fun focusedButton(): Focus? {
        for ((id, row) in rowsById) {
            val views = listOf(row) + BUTTONS.map { row.findViewById<View>(it) }
            val view = views.firstOrNull { it.isAccessibilityFocused || it.isFocused } ?: continue
            return Focus(id, view.id, view.isAccessibilityFocused)
        }
        return null
    }

    private fun restoreFocus(focus: Focus) {
        // The meal may have been deleted: then go to the top of the list.
        val row = rowsById[focus.mealId]
        val view = row?.findViewById<View>(focus.viewId) ?: row ?: container.getChildAt(0) ?: return
        view.post {
            if (view.isFocused || view.isAccessibilityFocused) return@post // the card stayed
            if (focus.spoken) {
                view.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null)
            } else {
                view.requestFocus()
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
            if (manage && meal.isConsumed) " · Consumed ✓" else ""
        kcal.text = "${formatInt(meal.kcal)} kcal$consumedTag"

        val res = row.resources
        edit.contentDescription = res.getString(R.string.edit_named, meal.name)
        delete.contentDescription = res.getString(R.string.delete_named, meal.name)
        consume.contentDescription =
            res.getString(if (meal.isConsumed) R.string.consumed_named else R.string.consume_named, meal.name)

        row.setBackgroundResource(
            if (meal.id == highlightId) R.drawable.bg_option_selected else R.drawable.bg_card
        )

        val clickHandler = onItemClick
        if (clickHandler != null) {
            row.isClickable = true
            row.isFocusable = true
            row.foreground = selectableForeground(row)
            row.setOnClickListener { clickHandler(meal) }
        }

        if (manage) {
            consume.isVisible = false
            edit.isVisible = true
            delete.isVisible = true
            edit.setOnClickListener { onEdit(meal) }
            delete.setOnClickListener { onDelete(meal) }
        } else {
            edit.isVisible = false
            delete.isVisible = false
            consume.isVisible = true

            if (meal.isConsumed) {
                consume.text = "Consumed ✓"
                consume.isEnabled = false
                consume.alpha = 1f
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

    private companion object {
        val BUTTONS = listOf(R.id.btnPlanConsume, R.id.btnPlanEdit, R.id.btnPlanDelete)
    }

    private fun selectableForeground(view: View): Drawable? {
        val tv = TypedValue()
        view.context.theme.resolveAttribute(android.R.attr.selectableItemBackground, tv, true)
        return ContextCompat.getDrawable(view.context, tv.resourceId)
    }
}
