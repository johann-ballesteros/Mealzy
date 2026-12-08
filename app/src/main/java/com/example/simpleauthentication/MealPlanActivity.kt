package com.example.simpleauthentication

import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Bundle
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
import com.google.firebase.firestore.FirebaseFirestore
import java.text.NumberFormat
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale

class MealPlanActivity : AppCompatActivity() {

    private val numberFormat = NumberFormat.getIntegerInstance(Locale.US)
    private val dateFormatter = DateTimeFormatter.ofPattern("MMMM d, yyyy", Locale.ENGLISH)

    private lateinit var weekStart: LocalDate
    private var selectedDate: LocalDate = LocalDate.now()

    private lateinit var dayButtons: List<Button>

    private lateinit var tvGreeting: TextView
    private lateinit var txtCurrentDate: TextView
    private lateinit var txtCalorieGoal: TextView
    private lateinit var txtTotalCalories: TextView
    private lateinit var txtRemainingCalories: TextView
    private lateinit var progressCalories: ProgressBar
    private lateinit var tvDailyMealTotalCalories: TextView

    private lateinit var tvBreakfastMeal: TextView
    private lateinit var tvBreakfastCalories: TextView
    private lateinit var tvLunchMeal: TextView
    private lateinit var tvLunchCalories: TextView
    private lateinit var tvDinnerMeal: TextView
    private lateinit var tvDinnerCalories: TextView
    private lateinit var tvSnacksMeal: TextView
    private lateinit var tvSnacksCalories: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_meal_plan)

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        bindViews()

        // Optional "date" extra (yyyy-MM-dd), e.g. from History; defaults to today.
        intent.getStringExtra("date")
            ?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            ?.let { selectedDate = it }

        // Monday of the selected date's week (ISO week: Monday..Sunday)
        weekStart = selectedDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

        dayButtons.forEachIndexed { index, button ->
            button.setOnClickListener {
                selectedDate = weekStart.plusDays(index.toLong())
                highlightSelectedDay()
                refresh()
            }
        }

        findViewById<Button>(R.id.btnAddBreakfast).setOnClickListener { openLogMeal("Breakfast") }
        findViewById<Button>(R.id.btnAddLunch).setOnClickListener { openLogMeal("Lunch") }
        findViewById<Button>(R.id.btnAddDinner).setOnClickListener { openLogMeal("Dinner") }
        findViewById<Button>(R.id.btnAddSnacks).setOnClickListener { openLogMeal("Snacks") }

        findViewById<LinearLayout>(R.id.btnMealPlan).setOnClickListener {
            // Already on Meal Plan
        }

        findViewById<LinearLayout>(R.id.btnLogMeal).setOnClickListener {
            startActivity(Intent(this, LogMealActivity::class.java))
        }

        findViewById<LinearLayout>(R.id.btnProfile).setOnClickListener {
            startActivity(Intent(this, ProfileActivity::class.java))
        }

        highlightSelectedDay()
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun bindViews() {
        tvGreeting = findViewById(R.id.tvGreeting)
        txtCurrentDate = findViewById(R.id.txtCurrentDate)
        txtCalorieGoal = findViewById(R.id.txtCalorieGoal)
        txtTotalCalories = findViewById(R.id.txtTotalCalories)
        txtRemainingCalories = findViewById(R.id.txtRemainingCalories)
        progressCalories = findViewById(R.id.progressCalories)
        tvDailyMealTotalCalories = findViewById(R.id.tvDailyMealTotalCalories)

        tvBreakfastMeal = findViewById(R.id.tvBreakfastMeal)
        tvBreakfastCalories = findViewById(R.id.tvBreakfastCalories)
        tvLunchMeal = findViewById(R.id.tvLunchMeal)
        tvLunchCalories = findViewById(R.id.tvLunchCalories)
        tvDinnerMeal = findViewById(R.id.tvDinnerMeal)
        tvDinnerCalories = findViewById(R.id.tvDinnerCalories)
        tvSnacksMeal = findViewById(R.id.tvSnacksMeal)
        tvSnacksCalories = findViewById(R.id.tvSnacksCalories)

        dayButtons = listOf(
            findViewById(R.id.btnMonday),
            findViewById(R.id.btnTuesday),
            findViewById(R.id.btnWednesday),
            findViewById(R.id.btnThursday),
            findViewById(R.id.btnFriday),
            findViewById(R.id.btnSaturday),
            findViewById(R.id.btnSunday)
        )
    }

    private fun highlightSelectedDay() {
        val selectedIndex = selectedDate.dayOfWeek.value - 1 // Monday = 1
        dayButtons.forEachIndexed { index, button ->
            if (index == selectedIndex) {
                button.backgroundTintList = ColorStateList.valueOf(Color.parseColor("#4F7942"))
                button.setTextColor(Color.parseColor("#FFFFFF"))
            } else {
                button.backgroundTintList = ColorStateList.valueOf(Color.parseColor("#D8F0CE"))
                button.setTextColor(Color.parseColor("#315B2B"))
            }
        }
    }

    private fun openLogMeal(mealType: String) {
        val intent = Intent(this, LogMealActivity::class.java)
        intent.putExtra("mealType", mealType)
        intent.putExtra("date", selectedDate.toString()) // yyyy-MM-dd
        startActivity(intent)
    }

    private fun refresh() {
        val requestedDate = selectedDate
        txtCurrentDate.text = requestedDate.format(dateFormatter)

        val user = FirebaseAuth.getInstance().currentUser
        if (user == null) {
            Router.route(this)
            return
        }

        FirebaseFirestore.getInstance()
            .collection("users")
            .document(user.uid)
            .get()
            .addOnSuccessListener { userDoc ->
                val fullName = userDoc.getString("fullName")?.trim().orEmpty()
                val firstName = fullName.split(" ").firstOrNull { it.isNotEmpty() } ?: "User"
                tvGreeting.text = "Hi, $firstName!"

                val goal = (userDoc.get("dailyCalorieGoal") as? Number)?.toInt() ?: 2000

                MealRepository.loadMealsForDate(
                    uid = user.uid,
                    date = requestedDate.toString(),
                    onResult = { meals ->
                        // Ignore stale responses if the user already switched days
                        if (requestedDate == selectedDate) render(goal, meals)
                    },
                    onError = { e ->
                        Toast.makeText(
                            this,
                            "Unable to load meals: ${e.message}",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                )
            }
            .addOnFailureListener { e ->
                Toast.makeText(
                    this,
                    "Unable to load profile: ${e.message}",
                    Toast.LENGTH_LONG
                ).show()
            }
    }

    private fun render(goal: Int, meals: List<Meal>) {
        fun slot(type: String, nameView: TextView, kcalView: TextView) {
            val items = meals.filter { it.mealType == type }
            nameView.text =
                if (items.isEmpty()) "No meal selected"
                else items.joinToString(", ") { it.name }
            kcalView.text = "${fmt(items.sumOf { it.kcal })} kcal"
        }

        slot("Breakfast", tvBreakfastMeal, tvBreakfastCalories)
        slot("Lunch", tvLunchMeal, tvLunchCalories)
        slot("Dinner", tvDinnerMeal, tvDinnerCalories)
        slot("Snacks", tvSnacksMeal, tvSnacksCalories)

        // Consumed counts every meal of the day, including Snacks
        val consumed = meals.sumOf { it.kcal }
        val remaining = goal - consumed

        txtCalorieGoal.text = "${fmt(goal)} kcal"
        txtTotalCalories.text = "Consumed: ${fmt(consumed)} kcal"
        txtRemainingCalories.text =
            if (remaining >= 0) "Remaining: ${fmt(remaining)} kcal"
            else "Over by ${fmt(-remaining)} kcal"

        progressCalories.max = goal.coerceAtLeast(1)
        progressCalories.progress = minOf(consumed, goal).coerceAtLeast(0)

        tvDailyMealTotalCalories.text = "Total Calories: ${fmt(consumed)} kcal"
    }

    private fun fmt(value: Int): String = numberFormat.format(value)
}