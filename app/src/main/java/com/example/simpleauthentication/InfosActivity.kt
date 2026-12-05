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
import kotlin.math.roundToInt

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

            // Stored as a Number (kg/week), per the schema
            val weeklySpeed = when (speedId) {
                R.id.rbSpeed025 -> 0.25
                R.id.rbSpeed05 -> 0.5
                R.id.rbSpeed075 -> 0.75
                R.id.rbSpeed1 -> 1.0
                else -> 0.5
            }

            val dailyCalorieGoal = calculateDailyCalorieGoal(
                gender, age, weight, height, goalWeight, activityLevel, weeklySpeed
            )

            val user = auth.currentUser

            if (user == null) {
                Toast.makeText(this, "Please log in again", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            val userData = hashMapOf<String, Any>(
                "gender" to gender,
                "age" to age,
                "activityLevel" to activityLevel,
                "weight" to weight,
                "height" to height,
                "goalWeight" to goalWeight,
                "weeklySpeed" to weeklySpeed,
                "dailyCalorieGoal" to dailyCalorieGoal,
                "profileCompleted" to true
            )

            btnNextInfo.isEnabled = false

            // merge: works even if the users/{uid} doc is missing, and keeps
            // fullName / email / username when it exists
            db.collection("users")
                .document(user.uid)
                .set(userData, SetOptions.merge())
                .addOnSuccessListener {
                    Toast.makeText(
                        this,
                        "Your daily goal: $dailyCalorieGoal kcal",
                        Toast.LENGTH_LONG
                    ).show()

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

    /**
     * Mifflin-St Jeor BMR x activity multiplier, then adjusted by the weekly
     * speed (about 7700 kcal per kg of body weight, spread over 7 days).
     * Losing weight subtracts, gaining adds, equal weights maintain.
     * A safety floor keeps the target from dropping too low.
     */
    private fun calculateDailyCalorieGoal(
        gender: String,
        age: Int,
        weight: Double,
        height: Double,
        goalWeight: Double,
        activityLevel: String,
        weeklySpeed: Double
    ): Int {
        val bmr = 10 * weight + 6.25 * height - 5 * age +
                if (gender == "Male") 5 else -161

        val multiplier = when (activityLevel) {
            "Sedentary" -> 1.2
            "Lightly Active" -> 1.375
            "Moderately Active" -> 1.55
            "Active" -> 1.725
            "Very Active" -> 1.9
            else -> 1.2
        }

        val maintenance = bmr * multiplier
        val dailyAdjustment = weeklySpeed * 7700 / 7

        val target = when {
            goalWeight < weight -> maintenance - dailyAdjustment
            goalWeight > weight -> maintenance + dailyAdjustment
            else -> maintenance
        }

        val floor = if (gender == "Male") 1500 else 1200
        return if (goalWeight < weight) {
            target.roundToInt().coerceAtLeast(floor)
        } else {
            target.roundToInt()
        }
    }
}