package com.mealzy.app.ui.splash

import android.os.Bundle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.mealzy.app.R
import com.mealzy.app.ui.Router
import com.mealzy.app.ui.common.padForSystemBars
import kotlinx.coroutines.launch

class SplashActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_splash)
        padForSystemBars()

        // The profile loads while the logo shows. Leaving the splash cancels both.
        lifecycleScope.launch { Router.open(this@SplashActivity, minMs = LOGO_MS) }
    }

    private companion object {
        /** Long enough to read the logo. */
        const val LOGO_MS = 700L
    }
}
