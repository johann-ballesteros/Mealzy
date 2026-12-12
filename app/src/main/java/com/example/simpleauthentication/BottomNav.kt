package com.example.simpleauthentication

import android.app.Activity
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils

object BottomNav {

    enum class Tab { MEAL_PLAN, LOG_MEAL, PROFILE }

    /**
     * Wires the included layout_bottom_nav: styles the selected tab and handles taps.
     * Home / Profile: dark green icon + bold label + mint highlight when selected, gray otherwise.
     * Plan Meals: orange tile with a white "+" normally. When selected, the whole tab gets a subtle
     * orange highlight and the tile inverts (white tile, orange outline, orange "+").
     * The label stays orange, bold when selected.
     */
    fun setup(activity: Activity, current: Tab) {
        bind(activity, current, Tab.MEAL_PLAN,
            R.id.btnMealPlan, R.id.ivNavMealPlan, R.id.tvNavMealPlan,
            MealPlanActivity::class.java)

        bind(activity, current, Tab.LOG_MEAL,
            R.id.btnLogMeal, R.id.ivNavLogMeal, R.id.tvNavLogMeal,
            LogMealActivity::class.java)

        bind(activity, current, Tab.PROFILE,
            R.id.btnProfile, R.id.ivNavProfile, R.id.tvNavProfile,
            ProfileActivity::class.java)
    }

    private fun bind(
        activity: Activity,
        current: Tab,
        tab: Tab,
        tabId: Int,
        iconId: Int,
        labelId: Int,
        target: Class<out Activity>
    ) {
        val selected = tab == current
        val tabView = activity.findViewById<View>(tabId)
        val icon = activity.findViewById<ImageView>(iconId)
        val label = activity.findViewById<TextView>(labelId)

        if (tab == Tab.LOG_MEAL) {
            val orange = ContextCompat.getColor(activity, R.color.mealzy_orange)

            if (selected) {
                val density = activity.resources.displayMetrics.density

                // Subtle orange highlight behind the whole tab (icon + label).
                tabView.background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = 22f * density
                    setColor(ColorUtils.setAlphaComponent(orange, 30)) // about 12% orange
                }

                // Inverted tile: white fill, orange outline, orange "+".
                icon.backgroundTintList = null
                icon.background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = 11f * density
                    setColor(ContextCompat.getColor(activity, R.color.white))
                    setStroke((2 * density).toInt(), orange)
                }
                icon.imageTintList = ColorStateList.valueOf(orange)
            } else {
                // Normal: orange tile, white "+". The tab keeps its layout ripple background.
                icon.setBackgroundResource(R.drawable.bg_nav_plus)
                icon.backgroundTintList = ColorStateList.valueOf(orange)
                icon.imageTintList = null
            }

            // The label stays orange in both states.
            label.setTextColor(orange)
        } else {
            val color = ContextCompat.getColor(
                activity,
                if (selected) R.color.mealzy_hero_start else R.color.mealzy_muted_light
            )
            icon.imageTintList = ColorStateList.valueOf(color)
            icon.setBackgroundResource(if (selected) R.drawable.bg_nav_active else 0)
            label.setTextColor(color)
        }
        label.setTypeface(null, if (selected) Typeface.BOLD else Typeface.NORMAL)

        tabView.setOnClickListener {
            if (selected) return@setOnClickListener // already here

            // If the screen is already in the stack, go back to it and close everything
            // above it; SINGLE_TOP reuses it instead of creating a copy.
            val intent = Intent(activity, target)
            intent.flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            activity.startActivity(intent)
        }
    }
}