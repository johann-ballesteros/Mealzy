package com.example.simpleauthentication

import android.app.Activity
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.ContextCompat

object BottomNav {

    enum class Tab { MEAL_PLAN, LOG_MEAL, PROFILE }

    /**
     * Wires the included layout_bottom_nav: styles the selected tab and handles taps.
     * Home / Profile: dark green icon + bold label + mint highlight when selected, gray otherwise.
     * Plan Meals: orange "+" tile that darkens (and the label goes bold) when selected.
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
        val icon = activity.findViewById<ImageView>(iconId)
        val label = activity.findViewById<TextView>(labelId)

        if (tab == Tab.LOG_MEAL) {
            // Orange tile: the icon stays white, only the tile and label colour change.
            val tile = ContextCompat.getColor(
                activity,
                if (selected) R.color.mealzy_orange_dark else R.color.mealzy_orange
            )
            icon.backgroundTintList = ColorStateList.valueOf(tile)
            label.setTextColor(tile)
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

        activity.findViewById<View>(tabId).setOnClickListener {
            if (selected) return@setOnClickListener // already here

            // If the screen is already in the stack, go back to it and close everything
            // above it; SINGLE_TOP reuses it instead of creating a copy.
            val intent = Intent(activity, target)
            intent.flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            activity.startActivity(intent)
        }
    }
}