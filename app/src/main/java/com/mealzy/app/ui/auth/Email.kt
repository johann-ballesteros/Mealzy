package com.mealzy.app.ui.auth

import android.util.Patterns

/** Passed to the view models, which stay free of Android classes. */
internal fun isEmail(text: String): Boolean = Patterns.EMAIL_ADDRESS.matcher(text).matches()
