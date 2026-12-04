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
        val etAimWeight = findViewById<EditText>(R.id.etGoalWeight)

        val btnNextInfo = findViewById<Button>(R.id.btnNextInfo)

        btnNextInfo.setOnClickListener {

            val genderId = rgGender.checkedRadioButtonId
            val activityId = rgActivity.checkedRadioButtonId
            val speedId = rgSpeed.checkedRadioButtonId

            val age = etAge.text.toString().trim().toIntOrNull()
            val weight = etWeight.text.toString().toDoubleOrNull()
            val height = etHeight.text.toString().toDoubleOrNull()
            val aimWeight = etAimWeight.text.toString().toDoubleOrNull()

            if (genderId == -1 || activityId == -1 || speedId == -1 ||
                age == null || weight == null || height == null || aimWeight == null
            ) {
                Toast.makeText(
                    this,
                    "Please complete all fields",
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }

            if (age < 10 || age > 100) {
                Toast.makeText(
                    this,
                    "Please enter an age between 10 and 100",
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }

            if (weight <= 0 || height <= 0 || aimWeight <= 0) {
                Toast.makeText(
                    this,
                    "Please enter valid measurements",
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }

            val gender = when (genderId) {
                R.id.rbMale -> "Male"
                R.id.rbFemale -> "Female"
                else -> ""
            }

            val activity = when (activityId) {
                R.id.rbSedentary -> "Sedentary"
                R.id.rbLight -> "Lightly Active"
                R.id.rbModerate -> "Moderately Active"
                R.id.rbActive -> "Active"
                R.id.rbVeryActive -> "Very Active"
                else -> ""
            }

            val speed = when (speedId) {
                R.id.rbSpeed025 -> "0.25 kg a week"
                R.id.rbSpeed05 -> "0.5 kg a week"
                R.id.rbSpeed075 -> "0.75 kg a week"
                R.id.rbSpeed1 -> "1 kg a week"
                else -> ""
            }

            val user = auth.currentUser

            if (user != null) {

                val userData = hashMapOf<String, Any>(
                    "gender" to gender,
                    "activityLevel" to activity,
                    "weight" to weight,
                    "height" to height,
                    "aimWeight" to aimWeight,
                    "weightLossSpeed" to speed
                )

                db.collection("users")
                    .document(user.uid)
                    .update(userData as Map<String, Any>)
                    .addOnSuccessListener {

                        Toast.makeText(
                            this,
                            "Information saved successfully!",
                            Toast.LENGTH_SHORT
                        ).show()

                        val intent = Intent(
                            this,
                            MealPlanActivity::class.java
                        )

                        startActivity(intent)
                        finish()
                    }
                    .addOnFailureListener { error ->
                        Toast.makeText(
                            this,
                            "Unable to save information: ${error.message}",
                            Toast.LENGTH_LONG
                        ).show()
                    }

            } else {
                Toast.makeText(
                    this,
                    "Please log in again",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }
}