package com.mealzy.app.ui

import android.app.Activity
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.withStarted
import com.mealzy.app.container
import com.mealzy.app.ui.auth.LoginActivity
import com.mealzy.app.ui.common.AppDialog
import com.mealzy.app.ui.common.attempt
import com.mealzy.app.ui.home.HomeActivity
import com.mealzy.app.ui.onboarding.OnboardingActivity
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Sends the user to login, onboarding or Home, depending on their account. */
object Router {

    /** False, after opening the login screen, when nobody is signed in. */
    fun requireSignIn(activity: ComponentActivity): Boolean {
        val signedIn = activity.container.auth.isSignedIn
        if (!signedIn) goTo(activity, LoginActivity::class.java)
        return signedIn
    }

    /** Opens the right screen, but not before [minMs] have passed. Cancelling it keeps the screen. */
    suspend fun open(activity: ComponentActivity, minMs: Long = 0) {
        val target = coroutineScope {
            launch { delay(minMs) }
            attempt { target(activity) }
        }
        activity.withStarted {
            target.onSuccess { goTo(activity, it) }.onFailure { showRetry(activity) }
        }
    }

    private suspend fun target(activity: ComponentActivity): Class<out Activity> {
        val container = activity.container
        return when {
            !container.auth.isSignedIn -> LoginActivity::class.java
            container.users.profile().completed -> HomeActivity::class.java
            else -> OnboardingActivity::class.java
        }
    }

    /** Still signed in, the profile just can't be read (e.g. first launch without internet). */
    private fun showRetry(activity: ComponentActivity) {
        AppDialog.retry(
            context = activity,
            title = "Can't reach Mealzy",
            message = "Check your internet connection and try again.",
            cancelText = "Log out",
            onRetry = { activity.lifecycleScope.launch { open(activity) } },
            onCancel = {
                activity.container.auth.signOut()
                goTo(activity, LoginActivity::class.java)
            }
        )
    }

    /** Opens [target] and closes every other screen. */
    fun goTo(activity: Activity, target: Class<out Activity>) {
        if (activity.isFinishing || activity.isDestroyed) return
        activity.startActivity(
            Intent(activity, target)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        )
        activity.finish()
    }
}
