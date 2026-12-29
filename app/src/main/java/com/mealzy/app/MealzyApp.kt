package com.mealzy.app

import android.app.Application
import com.mealzy.app.ui.common.ThemeMode

open class MealzyApp : Application() {

    open val container: AppContainer by lazy { FirebaseAppContainer(this) }

    override fun onCreate() {
        super.onCreate()
        ThemeMode.saved(this).apply()
    }
}
