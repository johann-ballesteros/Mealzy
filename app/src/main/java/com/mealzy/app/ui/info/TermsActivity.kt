package com.mealzy.app.ui.info

import android.os.Bundle
import android.widget.Button
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import com.mealzy.app.R
import com.mealzy.app.ui.common.padForSystemBars

class TermsActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_terms)

        padForSystemBars()

        findViewById<Button>(R.id.btnTermsBack).setOnClickListener { finish() }
    }
}
