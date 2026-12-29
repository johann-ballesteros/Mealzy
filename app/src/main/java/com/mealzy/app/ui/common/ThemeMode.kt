package com.mealzy.app.ui.common

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.edit

/** Light or dark colors: light until the user chooses. Kept on this phone, not in the account. */
enum class ThemeMode(val label: String, private val nightMode: Int) {
    LIGHT("Light", AppCompatDelegate.MODE_NIGHT_NO),
    DARK("Dark", AppCompatDelegate.MODE_NIGHT_YES),
    SYSTEM("Same as phone", AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM);

    /** Open screens are redrawn when this changes the colors. */
    fun apply() = AppCompatDelegate.setDefaultNightMode(nightMode)

    fun save(context: Context) = preferences(context).edit { putString(KEY, name) }

    companion object {
        private const val KEY = "theme"

        private fun preferences(context: Context) =
            context.getSharedPreferences("settings", Context.MODE_PRIVATE)

        fun saved(context: Context): ThemeMode {
            val name = preferences(context).getString(KEY, null)
            return entries.firstOrNull { it.name == name } ?: LIGHT
        }
    }
}
