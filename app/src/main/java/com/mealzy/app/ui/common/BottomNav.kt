package com.mealzy.app.ui.common

import android.app.Activity
import android.app.Activity.OVERRIDE_TRANSITION_CLOSE
import android.app.Activity.OVERRIDE_TRANSITION_OPEN
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.activity.ComponentActivity
import androidx.core.graphics.ColorUtils
import androidx.core.view.children
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.mealzy.app.R
import com.mealzy.app.ui.home.HomeActivity
import com.mealzy.app.ui.planner.PlannerActivity
import com.mealzy.app.ui.profile.ProfileActivity

object BottomNav {

    enum class Tab { MEAL_PLAN, LOG_MEAL, PROFILE }

    /** A tab was tapped, and its page isn't on screen yet. */
    private var switching = false

    /**
     * Wires the included layout_bottom_nav: styles the selected tab and handles taps.
     * Home / Profile: dark green icon + bold label + mint highlight when selected, gray otherwise.
     * Plan Meals: orange tile with a white "+" normally. When selected, the whole tab gets a subtle
     * orange highlight and the tile inverts (white tile, orange outline, orange "+").
     * The label stays orange, bold when selected.
     */
    fun setup(activity: ComponentActivity, current: Tab) {
        fadeBetweenTabs(activity)
        bind(activity, current, Tab.MEAL_PLAN,
            R.id.btnMealPlan, R.id.ivNavMealPlan, R.id.tvNavMealPlan,
            HomeActivity::class.java)

        bind(activity, current, Tab.LOG_MEAL,
            R.id.btnLogMeal, R.id.ivNavLogMeal, R.id.tvNavLogMeal,
            PlannerActivity::class.java)

        bind(activity, current, Tab.PROFILE,
            R.id.btnProfile, R.id.ivNavProfile, R.id.tvNavProfile,
            ProfileActivity::class.java)
    }

    private fun fadeBetweenTabs(activity: ComponentActivity) {
        // Theme.Mealzy.Tab does the same on older versions.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            activity.overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, R.anim.tab_in, R.anim.tab_stay)
            activity.overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, R.anim.tab_stay, R.anim.tab_out)
        }
        // The page grows into place. The bar at the bottom stays still.
        activity.lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                if (!switching) return
                switching = false
                activity.findViewById<ViewGroup>(R.id.main).children
                    .filter { it.findViewById<View>(R.id.btnMealPlan) == null }
                    .forEach { Motion.growIn(it, from = 0.97f) }
            }
        })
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
        tabView.isSelected = selected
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
                    setColor(ContextCompat.getColor(activity, R.color.mealzy_surface))
                    setStroke((2 * density).toInt(), orange)
                }
                icon.imageTintList = ColorStateList.valueOf(orange)
            } else {
                // Normal: orange tile, white "+". The tab keeps its layout ripple background.
                icon.setBackgroundResource(R.drawable.bg_nav_plus)
                icon.backgroundTintList = ColorStateList.valueOf(orange)
                icon.imageTintList = null
            }

            // The label stays orange in both states, in a shade that is dark enough to read.
            label.setTextColor(ContextCompat.getColor(activity, R.color.mealzy_orange_dark))
        } else {
            val color = ContextCompat.getColor(
                activity,
                if (selected) R.color.mealzy_nav_active else R.color.mealzy_muted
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
            switching = true
            activity.startActivity(intent)
        }
    }
}
