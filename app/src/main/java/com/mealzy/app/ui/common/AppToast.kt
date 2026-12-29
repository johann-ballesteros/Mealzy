package com.mealzy.app.ui.common

import android.app.Activity
import android.app.Dialog
import android.content.res.ColorStateList
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import androidx.annotation.DrawableRes
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import com.mealzy.app.R
import kotlin.math.roundToInt

/** Mealzy's own pop-up messages. Use these for all feedback, never android.widget.Toast. */
object AppToast {

    enum class Type(@DrawableRes val icon: Int, val colorRes: Int, val tintRes: Int) {
        PLANNED(R.drawable.ic_calendar, R.color.mealzy_green, R.color.mealzy_mint),
        CONSUMED(R.drawable.ic_meal, R.color.mealzy_green, R.color.mealzy_lime_tint),
        UPDATED(R.drawable.ic_edit, R.color.mealzy_teal, R.color.mealzy_teal_tint),
        DELETED(R.drawable.ic_trash, R.color.mealzy_danger, R.color.mealzy_coral_tint),
        SUCCESS(R.drawable.ic_check, R.color.mealzy_green, R.color.mealzy_mint),
        WARNING(R.drawable.ic_alert, R.color.mealzy_orange_dark, R.color.mealzy_amber_tint),
        ERROR(R.drawable.ic_close, R.color.mealzy_danger, R.color.mealzy_coral_tint)
    }

    private class Message(val type: Type, val title: String, val detail: String?)

    private const val SHOW_MS = 2800L

    private val handler = Handler(Looper.getMainLooper())
    private var current: View? = null
    private var hideRunnable: Runnable? = null
    private var pending: Message? = null

    fun success(activity: Activity, title: String, detail: String? = null) =
        show(activity, Type.SUCCESS, title, detail)

    fun warning(activity: Activity, title: String, detail: String? = null) =
        show(activity, Type.WARNING, title, detail)

    /** [over] is the open sheet or dialog that would otherwise cover the message. */
    fun error(activity: Activity, title: String, detail: String? = null, over: Dialog? = null) =
        show(activity, Type.ERROR, title, detail, over)

    /** For when the screen closes right after the action: the next screen shows it via [showPending]. */
    fun postNext(title: String, detail: String? = null, type: Type = Type.SUCCESS) {
        pending = Message(type, title, detail)
    }

    fun showPending(activity: Activity) {
        val message = pending ?: return
        pending = null
        show(activity, message.type, message.title, message.detail)
    }

    fun show(
        activity: Activity,
        type: Type,
        title: String,
        detail: String? = null,
        over: Dialog? = null
    ) {
        if (activity.isFinishing || activity.isDestroyed) return
        removeNow()

        val window = over?.takeIf { it.isShowing }?.window ?: activity.window
        val root = window.findViewById<ViewGroup>(android.R.id.content)
        val view = LayoutInflater.from(activity).inflate(R.layout.view_toast, root, false)
        val density = activity.resources.displayMetrics.density

        view.findViewById<TextView>(R.id.tvToastTitle).text = title
        view.findViewById<TextView>(R.id.tvToastDetail).apply {
            text = detail
            isVisible = !detail.isNullOrBlank()
        }
        // Screen readers read this out as soon as the message appears.
        ViewCompat.setAccessibilityPaneTitle(view, listOfNotNull(title, detail).joinToString(". "))
        fun tint(colorRes: Int) = ColorStateList.valueOf(ContextCompat.getColor(activity, colorRes))
        view.findViewById<ImageView>(R.id.ivToastIcon).apply {
            setImageResource(type.icon)
            imageTintList = tint(type.colorRes)
            backgroundTintList = tint(type.tintRes)
        }

        // Sit above the keyboard, or above the bottom navigation bar when the screen has one.
        val insets = ViewCompat.getRootWindowInsets(root)
        val bars = insets?.getInsets(WindowInsetsCompat.Type.systemBars())?.bottom ?: 0
        val keyboard = insets?.getInsets(WindowInsetsCompat.Type.ime())?.bottom ?: 0
        val hasNav = root.findViewById<View>(R.id.btnMealPlan) != null
        (view.layoutParams as FrameLayout.LayoutParams).bottomMargin = maxOf(
            bars + ((if (hasNav) 92 else 24) * density).roundToInt(),
            keyboard + (16 * density).roundToInt()
        )

        view.setOnClickListener { removeNow() }
        root.addView(view)
        current = view

        view.alpha = 0f
        view.translationY = 24 * density
        view.animate().alpha(1f).translationY(0f).setDuration(220).start()

        val hide = Runnable { fadeOut(view) }
        hideRunnable = hide
        handler.postDelayed(hide, showTime(activity))
    }

    /** Longer for people who asked Android for more time to read messages. */
    private fun showTime(activity: Activity): Long {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return SHOW_MS
        return activity.getSystemService(AccessibilityManager::class.java).getRecommendedTimeoutMillis(
            SHOW_MS.toInt(),
            AccessibilityManager.FLAG_CONTENT_TEXT or AccessibilityManager.FLAG_CONTENT_ICONS
        ).toLong()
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
