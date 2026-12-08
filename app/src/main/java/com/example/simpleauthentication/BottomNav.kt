package com.example.simpleauthentication

import android.app.Activity
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.view.View
import android.widget.ImageView
import android.widget.TextView

object BottomNav {

    enum class Tab { MEAL_PLAN, LOG_MEAL, PROFILE }

    private val ACTIVE = Color.parseColor("#4F7942")
    private val INACTIVE = Color.parseColor("#777777")

    /** Wires the included layout_bottom_nav: highlights [current] and handles taps. */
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
        val color = if (tab == current) ACTIVE else INACTIVE
        activity.findViewById<ImageView>(iconId).imageTintList = ColorStateList.valueOf(color)
        activity.findViewById<TextView>(labelId).setTextColor(color)

        activity.findViewById<View>(tabId).setOnClickListener {
            if (tab == current) return@setOnClickListener // already here

            // If the screen is already in the stack, go back to it and close everything
            // above it; SINGLE_TOP reuses it instead of creating a copy.
            val intent = Intent(activity, target)
            intent.flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            activity.startActivity(intent)
        }
    }
}