package com.example.simpleauthentication

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import kotlin.math.roundToInt

/** Results page: goal summary shown after the profile questions. */
class PlanActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_plan)

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        findViewById<Button>(R.id.btnStartPlan).setOnClickListener {
            val intent = Intent(this, MealPlanActivity::class.java)
            intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            startActivity(intent)
            finish()
        }

        loadPlan()
    }

    private fun loadPlan() {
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
                render(doc)
                showContent()
            }
            .addOnFailureListener { e ->
                Toast.makeText(this, "Couldn't load your plan: ${e.message}", Toast.LENGTH_LONG).show()
                showContent()
            }
    }

    private fun showContent() {
        findViewById<View>(R.id.pbPlanLoading).visibility = View.GONE
        findViewById<View>(R.id.llPlanContent).visibility = View.VISIBLE
    }

    private fun render(doc: DocumentSnapshot) {
        val weight = doc.getDouble("weight")
        val height = doc.getDouble("height")
        val age = doc.getLong("age")?.toInt()
        val gender = doc.getString("gender")
        val activity = doc.getString("activityLevel")
        val speed = doc.getDouble("weeklySpeed") ?: 0.0
        val storedKcal = doc.getLong("dailyCalorieGoal")?.toInt()

        // Older accounts have no goalType, so work it out from their saved goal weight.
        val goalWeight = doc.getDouble("goalWeight")
        val goal = doc.getString("goalType") ?: when {
            weight == null || goalWeight == null -> null
            goalWeight < weight -> "Lose Weight"
            goalWeight > weight -> "Gain Weight"
            else -> "Maintain Weight"
        }

        text(R.id.tvPlanGoal, goal ?: "—")
        text(R.id.tvPlanWeight, weight?.let { "${number(it)} kg" } ?: "—")
        text(R.id.tvPlanTarget, storedKcal?.let { kcal(it) } ?: "—")

        val hasPace = goal == "Lose Weight" || goal == "Gain Weight"
        findViewById<View>(R.id.rowPlanPace).visibility = if (hasPace) View.VISIBLE else View.GONE
        text(R.id.tvPlanSpeed, if (speed > 0) "${number(speed)} kg/week" else "—")

        if (weight == null || height == null || age == null || gender == null || activity == null) return

        val maintenance = CalorieCalculator.tdee(
            CalorieCalculator.bmr(gender, weight, height, age), activity
        )
        text(R.id.tvPlanMaintenance, kcal(maintenance.roundToInt()))

        if (goal == null) return

        // The calculator only needs to know the direction of the goal.
        val direction = when (goal) {
            "Lose Weight" -> -1.0
            "Gain Weight" -> 1.0
            else -> 0.0
        }
        val result = CalorieCalculator.dailyGoal(
            gender, weight, height, age, activity, weight + direction, speed
        )
        text(R.id.tvPlanTarget, kcal(storedKcal ?: result.kcal))
        findViewById<View>(R.id.tvPlanNote).visibility =
            if (result.hitFloor) View.VISIBLE else View.GONE
    }

    private fun text(id: Int, value: String) {
        findViewById<TextView>(id).text = value
    }

    private fun kcal(value: Int): String = "%,d kcal".format(value)

    private fun number(v: Double): String =
        if (v == v.toLong().toDouble()) v.toLong().toString() else v.toString()
}