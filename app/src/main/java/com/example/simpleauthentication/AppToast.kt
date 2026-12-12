package com.example.simpleauthentication

import android.app.Activity
import android.content.res.ColorStateList
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import kotlin.math.roundToInt

/** Mealzy-styled pop-up feedback (replaces the stock Android Toast). */
object AppToast {

    enum class Type(val symbol: String, val colorRes: Int) {
        SUCCESS("✓", R.color.mealzy_green),
        WARNING("!", R.color.mealzy_amber),
        ERROR("✕", R.color.mealzy_danger)
    }

    private const val SHOW_MS = 2400L

    private val handler = Handler(Looper.getMainLooper())
    private var current: View? = null
    private var hideRunnable: Runnable? = null
    private var pending: Pair<String, Type>? = null

    fun success(activity: Activity, message: String) = show(activity, message, Type.SUCCESS)
    fun warning(activity: Activity, message: String) = show(activity, message, Type.WARNING)
    fun error(activity: Activity, message: String) = show(activity, message, Type.ERROR)

    /** For when the screen closes right after the action: the next screen shows it via [showPending]. */
    fun postNext(message: String, type: Type = Type.SUCCESS) {
        pending = message to type
    }

    fun showPending(activity: Activity) {
        val p = pending ?: return
        pending = null
        show(activity, p.first, p.second)
    }

    fun show(activity: Activity, message: String, type: Type) {
        if (activity.isFinishing || activity.isDestroyed) return
        removeNow()

        val root = activity.findViewById<ViewGroup>(android.R.id.content)
        val view = LayoutInflater.from(activity).inflate(R.layout.view_toast, root, false)
        val density = activity.resources.displayMetrics.density

        view.findViewById<TextView>(R.id.tvToastMessage).text = message
        val icon = view.findViewById<TextView>(R.id.tvToastIcon)
        icon.text = type.symbol
        icon.backgroundTintList =
            ColorStateList.valueOf(ContextCompat.getColor(activity, type.colorRes))

        // Sit above the bottom navigation bar when the screen has one.
        val hasNav = activity.findViewById<View>(R.id.btnMealPlan) != null
        val bars = ViewCompat.getRootWindowInsets(root)
            ?.getInsets(WindowInsetsCompat.Type.systemBars())
        (view.layoutParams as FrameLayout.LayoutParams).bottomMargin =
            (bars?.bottom ?: 0) + ((if (hasNav) 96 else 32) * density).roundToInt()

        view.setOnClickListener { removeNow() }
        root.addView(view)
        current = view

        view.alpha = 0f
        view.translationY = 24 * density
        view.animate().alpha(1f).translationY(0f).setDuration(220).start()

        val hide = Runnable { fadeOut(view) }
        hideRunnable = hide
        handler.postDelayed(hide, SHOW_MS)
    }

    private fun fadeOut(view: View) {
        if (current === view) current = null
        hideRunnable = null
        view.animate()
            .alpha(0f)
            .translationY(16 * view.resources.displayMetrics.density)
            .setDuration(180)
            .withEndAction { (view.parent as? ViewGroup)?.removeView(view) }
            .start()
    }

    private fun removeNow() {
        hideRunnable?.let { handler.removeCallbacks(it) }
        hideRunnable = null
        current?.let {
            it.animate().cancel()
            (it.parent as? ViewGroup)?.removeView(it)
        }
        current = null
    }
}