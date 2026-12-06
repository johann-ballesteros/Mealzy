package com.example.simpleauthentication

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import kotlin.math.abs
import kotlin.math.ceil

class PlanActivity : AppCompatActivity() {

    private companion object {
        const val KCAL_PER_KG_WEEK = 1100.0 // same constant CalorieCalculator uses
    }

    private lateinit var pbLoading: ProgressBar
    private lateinit var llContent: LinearLayout
    private lateinit var tvTarget: TextView
    private lateinit var tvNote: TextView
    private lateinit var tvBmr: TextView
    private lateinit var tvMaintenance: TextView
    private lateinit var tvWeights: TextView
    private lateinit var tvSpeed: TextView
    private lateinit var tvWeeks: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_plan)

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        pbLoading = findViewById(R.id.pbPlanLoading)
        llContent = findViewById(R.id.llPlanContent)
        tvTarget = findViewById(R.id.tvPlanTarget)
        tvNote = findViewById(R.id.tvPlanNote)
        tvBmr = findViewById(R.id.tvPlanBmr)
        tvMaintenance = findViewById(R.id.tvPlanMaintenance)
        tvWeights = findViewById(R.id.tvPlanWeights)
        tvSpeed = findViewById(R.id.tvPlanSpeed)
        tvWeeks = findViewById(R.id.tvPlanWeeks)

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
            .addOnSuccessListener { document ->
                render(document)
                showContent()
            }
            .addOnFailureListener { e ->
                Toast.makeText(this, "Couldn't load your plan: ${e.message}", Toast.LENGTH_LONG).show()
                showContent() // placeholders stay as "—"; Start My Plan still works
            }
    }

    private fun showContent() {
        pbLoading.visibility = View.GONE
        llContent.visibility = View.VISIBLE
    }

    private fun render(doc: DocumentSnapshot) {
        val gender = doc.getString("gender")
        val activity = doc.getString("activityLevel")
        val age = doc.getLong("age")?.toInt()
        val weight = doc.getDouble("weight")
        val height = doc.getDouble("height")
        val goal = doc.getDouble("goalWeight")
        val speed = doc.getDouble("weeklySpeed")
        val storedKcal = doc.getLong("dailyCalorieGoal")?.toInt()

        if (gender == null || activity == null || age == null || weight == null ||
            height == null || goal == null || speed == null
        ) {
            storedKcal?.let { tvTarget.text = formatKcal(it) }
            return
        }

        val bmr = CalorieCalculator.bmr(gender, weight, height, age)
        val maintenance = CalorieCalculator.tdee(bmr, activity)
        val result = CalorieCalculator.dailyGoal(gender, weight, height, age, activity, goal, speed)

        // Show the saved target; fall back to the recomputed one if it's missing.
        val target = storedKcal ?: result.kcal

        tvTarget.text = formatKcal(target)
        tvBmr.text = "${Math.round(bmr)} kcal"
        tvMaintenance.text = "${Math.round(maintenance)} kcal"
        tvWeights.text = "%.1f kg → %.1f kg".format(weight, goal)

        // If the safety floor kicked in, the real pace is slower than the chosen one.
        val effectiveSpeed = if (result.hitFloor) {
            ((maintenance - target) / KCAL_PER_KG_WEEK).coerceAtLeast(0.0)
        } else {
            speed
        }

        tvSpeed.text = if (result.hitFloor) {
            "≈ %.2f kg / week (adjusted)".format(effectiveSpeed)
        } else {
            "%s kg / week".format(formatSpeed(speed))
        }

        tvWeeks.text = if (effectiveSpeed > 0) {
            val weeks = ceil(abs(weight - goal) / effectiveSpeed).toInt()
            if (weeks == 1) "about 1 week" else "about $weeks weeks"
        } else {
            "—"
        }

        tvNote.visibility = if (result.hitFloor) View.VISIBLE else View.GONE
    }

    private fun formatKcal(kcal: Int): String = "%,d".format(kcal)

    private fun formatSpeed(speed: Double): String =
        if (speed == speed.toLong().toDouble()) speed.toLong().toString() else speed.toString()
}