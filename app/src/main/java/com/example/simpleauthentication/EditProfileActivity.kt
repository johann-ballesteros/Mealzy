package com.example.simpleauthentication

import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.Spinner
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.annotation.ArrayRes
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlin.math.abs

class EditProfileActivity : AppCompatActivity() {

    // Same order as @array/speed_options
    private val speedValues = doubleArrayOf(0.25, 0.5, 0.75, 1.0)

    private lateinit var etName: EditText
    private lateinit var etAge: EditText
    private lateinit var spGender: Spinner
    private lateinit var etWeight: EditText
    private lateinit var etHeight: EditText
    private lateinit var etGoalWeight: EditText
    private lateinit var spSpeed: Spinner
    private lateinit var spActivity: Spinner
    private lateinit var btnSave: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_edit_profile)

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        etName = findViewById(R.id.etEditName)
        etAge = findViewById(R.id.etEditAge)
        spGender = findViewById(R.id.spEditGender)
        etWeight = findViewById(R.id.etEditWeight)
        etHeight = findViewById(R.id.etEditHeight)
        etGoalWeight = findViewById(R.id.etEditGoalWeight)
        spSpeed = findViewById(R.id.spEditSpeed)
        spActivity = findViewById(R.id.spEditActivity)
        btnSave = findViewById(R.id.btnSaveProfile)

        findViewById<ImageButton>(R.id.btnEditBack).setOnClickListener { finish() }

        // Disabled until the saved profile has loaded, so a blank form can never be saved.
        btnSave.isEnabled = false
        btnSave.setOnClickListener { saveProfile() }

        loadProfile()
    }

    // ---------- Load ----------

    private fun loadProfile() {
        val user = FirebaseAuth.getInstance().currentUser
        if (user == null) {
            Router.route(this)
            return
        }

        FirebaseFirestore.getInstance()
            .collection("users")
            .document(user.uid)
            .get()
            .addOnSuccessListener { doc ->
                prefill(doc)
                btnSave.isEnabled = true
            }
            .addOnFailureListener { e ->
                Toast.makeText(this, "Unable to load profile: ${e.message}", Toast.LENGTH_LONG).show()
            }
    }

    private fun prefill(doc: DocumentSnapshot) {
        etName.setText(doc.getString("fullName").orEmpty())

        (doc.get("age") as? Number)?.let { etAge.setText(it.toInt().toString()) }
        (doc.get("weight") as? Number)?.let { etWeight.setText(formatNumber(it.toDouble())) }
        (doc.get("height") as? Number)?.let { etHeight.setText(formatNumber(it.toDouble())) }
        (doc.get("goalWeight") as? Number)?.let { etGoalWeight.setText(formatNumber(it.toDouble())) }

        spGender.setSelection(indexInArray(R.array.gender_options, doc.getString("gender")))
        spActivity.setSelection(indexInArray(R.array.activity_options, doc.getString("activityLevel")))

        val savedSpeed = (doc.get("weeklySpeed") as? Number)?.toDouble()
        val speedIndex = if (savedSpeed == null) -1
        else speedValues.indexOfFirst { abs(it - savedSpeed) < 0.001 }
        spSpeed.setSelection(if (speedIndex >= 0) speedIndex else 1) // default 0.5 kg/week
    }

    private fun indexInArray(@ArrayRes arrayId: Int, value: String?): Int =
        resources.getStringArray(arrayId).indexOf(value).coerceAtLeast(0)

    private fun formatNumber(v: Double): String =
        if (v == v.toLong().toDouble()) v.toLong().toString() else v.toString()

    // ---------- Save ----------

    private fun saveProfile() {
        val name = etName.text.toString().trim()
        val age = etAge.text.toString().trim().toIntOrNull()
        val weight = etWeight.text.toString().trim().toDoubleOrNull()
        val height = etHeight.text.toString().trim().toDoubleOrNull()
        val goalWeight = etGoalWeight.text.toString().trim().toDoubleOrNull()

        if (name.isEmpty()) {
            Toast.makeText(this, "Please enter your name", Toast.LENGTH_SHORT).show()
            return
        }
        if (age == null || weight == null || height == null || goalWeight == null) {
            Toast.makeText(this, "Please complete all fields", Toast.LENGTH_SHORT).show()
            return
        }
        if (age < 10 || age > 100) {
            Toast.makeText(this, "Please enter an age between 10 and 100", Toast.LENGTH_SHORT).show()
            return
        }
        if (weight <= 0 || height <= 0 || goalWeight <= 0) {
            Toast.makeText(this, "Please enter valid measurements", Toast.LENGTH_SHORT).show()
            return
        }
        if (goalWeight == weight) {
            Toast.makeText(
                this,
                "Goal weight must be different from your current weight",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        val user = FirebaseAuth.getInstance().currentUser
        if (user == null) {
            Toast.makeText(this, "Please log in again", Toast.LENGTH_SHORT).show()
            return
        }

        val gender = spGender.selectedItem.toString()
        val activityLevel = spActivity.selectedItem.toString()
        val weeklySpeed = speedValues[spSpeed.selectedItemPosition]

        val result = CalorieCalculator.dailyGoal(
            gender = gender,
            weightKg = weight,
            heightCm = height,
            age = age,
            activityLevel = activityLevel,
            goalWeightKg = goalWeight,
            weeklySpeed = weeklySpeed
        )

        val updates = hashMapOf<String, Any>(
            "fullName" to name,
            "gender" to gender,
            "age" to age,
            "activityLevel" to activityLevel,
            "weight" to weight,
            "height" to height,
            "goalWeight" to goalWeight,
            "weeklySpeed" to weeklySpeed,
            "dailyCalorieGoal" to result.kcal
        )

        btnSave.isEnabled = false

        // Profile fields and the recalculated goal go out in one write.
        FirebaseFirestore.getInstance()
            .collection("users")
            .document(user.uid)
            .set(updates, SetOptions.merge())
            .addOnSuccessListener {
                Toast.makeText(
                    this,
                    "Profile updated. New daily goal: ${"%,d".format(result.kcal)} kcal",
                    Toast.LENGTH_LONG
                ).show()
                finish()
            }
            .addOnFailureListener { e ->
                btnSave.isEnabled = true
                Toast.makeText(this, "Unable to save: ${e.message}", Toast.LENGTH_LONG).show()
            }
    }
}