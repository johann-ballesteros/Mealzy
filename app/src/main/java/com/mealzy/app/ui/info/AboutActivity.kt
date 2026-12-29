package com.mealzy.app.ui.info

import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import com.mealzy.app.BuildConfig
import com.mealzy.app.R
import com.mealzy.app.ui.common.padForSystemBars

class AboutActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_about)

        padForSystemBars()

        findViewById<TextView>(R.id.tvInfoVersion).text = getString(R.string.app_version, BuildConfig.VERSION_NAME)

        findViewById<Button>(R.id.btnInfoBack).setOnClickListener { finish() }
    }
}
