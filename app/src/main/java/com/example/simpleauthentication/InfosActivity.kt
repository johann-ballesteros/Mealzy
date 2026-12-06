package com.example.simpleauthentication

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.RadioGroup
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions

class InfosActivity : AppCompatActivity() {

    val auth = FirebaseAuth.getInstance()
    val db = FirebaseFirestore.getInstance()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_infos)

        val rgGender = findViewById<RadioGroup>(R.id.rgGender)
        val rgActivity = findViewById<RadioGroup>(R.id.rgActivity)
        val rgSpeed = findViewById<RadioGroup>(R.id.rgSpeed)

        val etAge = findViewById<EditText>(R.id.etAge)
        val etWeight = findViewById<EditText>(R.id.etCurrentWeight)
        val etHeight = findViewById<EditText>(R.id.etHeight)
        val etGoalWeight = findViewById<EditText>(R.id.etGoalWeight)

        val btnNextInfo = findViewById<Button>(R.id.btnNextInfo)

        btnNextInfo.setOnClickListener {

            val genderId = rgGender.checkedRadioButtonId
            val activityId = rgActivity.checkedRadioButtonId
            val speedId = rgSpeed.checkedRadioButtonId

            val age = etAge.text.toString().trim().toIntOrNull()
            val weight = etWeight.text.toString().trim().toDoubleOrNull()
            val height = etHeight.text.toString().trim().toDoubleOrNull()
            val goalWeight = etGoalWeight.text.toString().trim().toDoubleOrNull()

            if (genderId == -1 || activityId == -1 || speedId == -1 ||
                age == null || weight == null || height == null || goalWeight == null
            ) {
                Toast.makeText(this, "Please complete all fields", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            if (age < 10 || age > 100) {
                Toast.makeText(this, "Please enter an age between 10 and 100", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            if (weight <= 0 || height <= 0 || goalWeight <= 0) {
                Toast.makeText(this, "Please enter valid measurements", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            if (goalWeight == weight) {
                Toast.makeText(
                    this,
                    "Goal weight must be different from your current weight",
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }

            val gender = when (genderId) {
                R.id.rbMale -> "Male"
                R.id.rbFemale -> "Female"
                else -> ""
            }

            val activityLevel = when (activityId) {
                R.id.rbSedentary -> "Sedentary"
                R.id.rbLight -> "Lightly Active"
                R.id.rbModerate -> "Moderately Active"
                R.id.rbActive -> "Active"
                R.id.rbVeryActive -> "Very Active"
                else -> ""
            }

            // Stored as a Number (kg/week), never a string
            val weeklySpeed = when (speedId) {
                R.id.rbSpeed025 -> 0.25
                R.id.rbSpeed05 -> 0.5
                R.id.rbSpeed075 -> 0.75
                R.id.rbSpeed1 -> 1.0
                else -> 0.5
            }

            val user = auth.currentUser
            if (user == null) {
                Toast.makeText(this, "Please log in again", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            val result = CalorieCalculator.dailyGoal(
                gender = gender,
                weightKg = weight,
                heightCm = height,
                age = age,
                activityLevel = activityLevel,
                goalWeightKg = goalWeight,
                weeklySpeed = weeklySpeed
            )

            val userData = hashMapOf<String, Any>(
                "gender" to gender,
                "age" to age,
                "activityLevel" to activityLevel,
                "weight" to weight,
                "height" to height,
                "goalWeight" to goalWeight,
                "weeklySpeed" to weeklySpeed,
                "dailyCalorieGoal" to result.kcal,
                "profileCompleted" to true
            )

            btnNextInfo.isEnabled = false

            // One write: set + merge works even if users/{uid} is missing and
            // keeps fullName / email / username when it exists.
            db.collection("users")
                .document(user.uid)
                .set(userData, SetOptions.merge())
                .addOnSuccessListener {
                    val message = if (result.hitFloor) {
                        "That speed was too aggressive, so your goal was set to the " +
                                "safe minimum: ${result.kcal} kcal"
                    } else {
                        "Your daily goal: ${result.kcal} kcal"
                    }
                    Toast.makeText(this, message, Toast.LENGTH_LONG).show()

                    // TODO (next step): open PlanActivity instead
                    val intent = Intent(this, MealPlanActivity::class.java)
                    intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                    startActivity(intent)
                    finish()
                }
                .addOnFailureListener { error ->
                    btnNextInfo.isEnabled = true
                    Toast.makeText(
                        this,
                        "Unable to save information: ${error.message}",
                        Toast.LENGTH_LONG
                    ).show()
                }
        }
    }
}