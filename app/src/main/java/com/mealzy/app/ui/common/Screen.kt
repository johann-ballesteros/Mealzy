package com.mealzy.app.ui.common

import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.viewModels
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.mealzy.app.AppContainer
import com.mealzy.app.R
import com.mealzy.app.container
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

/** The screen's view model, built from the app's shared objects on first use. */
inline fun <reified VM : ViewModel> ComponentActivity.screenViewModel(
    noinline create: (AppContainer) -> VM
): Lazy<VM> = viewModels { viewModelFactory { initializer { create(container) } } }

/** Runs [action] for every value while the screen is visible. */
fun <T> ComponentActivity.collectWhileStarted(flow: Flow<T>, action: suspend (T) -> Unit) {
    lifecycleScope.launch {
        repeatOnLifecycle(Lifecycle.State.STARTED) { flow.collect { action(it) } }
    }
}

/** Keeps the root view (R.id.main) clear of the status and navigation bars. */
fun ComponentActivity.padForSystemBars() {
    val root = findViewById<View>(R.id.main)
    val own = Insets.of(root.paddingLeft, root.paddingTop, root.paddingRight, root.paddingBottom)
    ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
        val bars = Insets.add(insets.getInsets(WindowInsetsCompat.Type.systemBars()), own)
        v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
        insets
    }
}

/** Like runCatching, but lets a cancelled coroutine stop instead of treating it as a failure. */
inline fun <T> attempt(block: () -> T): Result<T> = try {
    Result.success(block())
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    Result.failure(e)
}
