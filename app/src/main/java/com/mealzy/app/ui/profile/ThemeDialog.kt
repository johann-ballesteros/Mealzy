package com.mealzy.app.ui.profile

import android.app.Activity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.isVisible
import com.mealzy.app.R
import com.mealzy.app.ui.common.ThemeMode
import com.mealzy.app.ui.common.cardDialog

/** Lets the user choose light or dark colors. The choice is used right away. */
fun showThemeDialog(activity: Activity, onChosen: (ThemeMode) -> Unit) {
    val view = activity.layoutInflater.inflate(R.layout.dialog_theme, null)
    val options = view.findViewById<LinearLayout>(R.id.llThemeOptions)
    val dialog = cardDialog(activity, view)
    val current = ThemeMode.saved(activity)
    for (mode in ThemeMode.entries) {
        val row = activity.layoutInflater.inflate(R.layout.item_theme_option, options, false)
        val selected = mode == current
        row.findViewById<TextView>(R.id.tvThemeName).text = mode.label
        row.findViewById<View>(R.id.ivThemeSelected).isVisible = selected
        row.isSelected = selected
        row.setBackgroundResource(if (selected) R.drawable.bg_option_selected else R.drawable.bg_field)
        row.setOnClickListener {
            dialog.dismiss()
            mode.save(activity)
            onChosen(mode)
            mode.apply()
        }
        options.addView(row)
    }
    dialog.show()
}
