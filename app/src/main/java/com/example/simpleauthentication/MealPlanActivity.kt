package com.example.simpleauthentication

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.ImageButton
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.material.datepicker.MaterialDatePicker
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

class MealPlanActivity : AppCompatActivity() {

    private val numberFormat = NumberFormat.getIntegerInstance(Locale.US)
    private val fullDateFormatter = DateTimeFormatter.ofPattern("MMMM d, yyyy", Locale.ENGLISH)
    private val shortDateFormatter = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.ENGLISH)
    private val shortDateYearFormatter = DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", Locale.ENGLISH)

    private var selectedDate: LocalDate = LocalDate.now()

    private lateinit var tvGreeting: TextView
    private lateinit var tvDayLabel: TextView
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

        setupDateNavigator()

        findViewById<Button>(R.id.btnAddBreakfast).setOnClickListener { openLogMeal("Breakfast") }
        findViewById<Button>(R.id.btnAddLunch).setOnClickListener { openLogMeal("Lunch") }
        findViewById<Button>(R.id.btnAddDinner).setOnClickListener { openLogMeal("Dinner") }
        findViewById<Button>(R.id.btnAddSnacks).setOnClickListener { openLogMeal("Snacks") }

        BottomNav.setup(this, BottomNav.Tab.MEAL_PLAN)
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun bindViews() {
        tvGreeting = findViewById(R.id.tvGreeting)
        tvDayLabel = findViewById(R.id.tvDayLabel)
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
    }

    // ---------- Date navigator ----------

    private fun setupDateNavigator() {
        findViewById<ImageButton>(R.id.btnPrevDay).setOnClickListener {
            selectedDate = selectedDate.minusDays(1)
            refresh()
        }
        findViewById<ImageButton>(R.id.btnNextDay).setOnClickListener {
            selectedDate = selectedDate.plusDays(1)
            refresh()
        }
        findViewById<View>(R.id.btnPickDate).setOnClickListener { showDatePicker() }
    }

    private fun showDatePicker() {
        // MaterialDatePicker works in UTC milliseconds.
        val initial = selectedDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

        val picker = MaterialDatePicker.Builder.datePicker()
            .setTitleText("Select date")
            .setSelection(initial)
            .build()

        picker.addOnPositiveButtonClickListener { millis ->
            selectedDate = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
            refresh()
        }
        picker.show(supportFragmentManager, "mealDatePicker")
    }

    /** "Today", or "Thu, Dec 10" (with the year when it isn't the current year). */
    private fun updateDateHeader() {
        val today = LocalDate.now()
        tvDayLabel.text = when {
            selectedDate == today -> "Today"
            selectedDate.year == today.year -> selectedDate.format(shortDateFormatter)
            else -> selectedDate.format(shortDateYearFormatter)
        }
        txtCurrentDate.text = selectedDate.format(fullDateFormatter)
    }

    // ---------- Navigation to Log Meal ----------

    private fun openLogMeal(mealType: String) {
        val intent = Intent(this, LogMealActivity::class.java)
        intent.putExtra("mealType", mealType)
        intent.putExtra("date", selectedDate.toString()) // yyyy-MM-dd
        startActivity(intent)
    }

    // ---------- Data ----------

    private fun refresh() {
        val requestedDate = selectedDate
        updateDateHeader()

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
                else items
                    .groupBy { it.name } // keeps first-seen order
                    .entries
                    .joinToString(", ") { (name, group) ->
                        if (group.size > 1) "$name ×${group.size}" else name
                    }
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