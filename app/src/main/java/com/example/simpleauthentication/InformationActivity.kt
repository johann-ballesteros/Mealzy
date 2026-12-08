package com.example.simpleauthentication

import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

class InformationActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_information)

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        val versionName = try {
            packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
                .versionName
        } catch (e: Exception) {
            null
        }
        findViewById<TextView>(R.id.tvInfoVersion).text = "Version ${versionName ?: "1.0"}"

        findViewById<Button>(R.id.btnInfoBack).setOnClickListener { finish() }
    }
}