package com.example.simpleauthentication

import android.os.Bundle
import android.text.InputType
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AlertDialog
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
import kotlin.math.abs
import kotlin.math.roundToInt

/** Home dashboard: calorie progress for a day, plus that day's meals with Consume buttons. */
class MealPlanActivity : AppCompatActivity() {

    private val numberFormat = NumberFormat.getIntegerInstance(Locale.US)
    private val fullDateFormatter = DateTimeFormatter.ofPattern("MMMM d, yyyy", Locale.ENGLISH)
    private val shortDateFormatter = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.ENGLISH)
    private val shortDateYearFormatter = DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", Locale.ENGLISH)

    private val mealTypes = listOf("Breakfast", "Lunch", "Dinner", "Snacks")

    private val quotes = listOf(
        "Small steps every day add up to big results.",
        "Progress, not perfection.",
        "Eat well, feel well, live well.",
        "Consistency beats intensity.",
        "Today's choices are tomorrow's energy.",
        "You don't have to be perfect, just keep going.",
        "Nourish your body, it's doing a lot for you."
    )

    private var selectedDate: LocalDate = LocalDate.now()

    private lateinit var tvGreeting: TextView
    private lateinit var tvDayLabel: TextView
    private lateinit var txtCurrentDate: TextView
    private lateinit var txtCalorieGoal: TextView
    private lateinit var txtTotalCalories: TextView      // consumed (number only)
    private lateinit var txtRemainingCalories: TextView  // remaining (number only)
    private lateinit var tvRemainingLabel: TextView
    private lateinit var tvStatus: TextView
    private lateinit var tvMealCount: TextView
    private lateinit var tvPlanEmpty: TextView
    private lateinit var progressCalories: ProgressBar
    private lateinit var planAdapter: PlanAdapter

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

        findViewById<TextView>(R.id.tvQuote).text =
            quotes[LocalDate.now().dayOfYear % quotes.size]

        planAdapter = PlanAdapter(
            container = findViewById(R.id.llPlan),
            manage = false,
            onConsume = { meal -> consume(meal) }
        )

        setupDateNavigator()

        findViewById<Button>(R.id.btnAddUnplanned).setOnClickListener { showUnplannedDialog() }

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
        tvRemainingLabel = findViewById(R.id.tvRemainingLabel)
        tvStatus = findViewById(R.id.tvStatus)
        tvMealCount = findViewById(R.id.tvMealCount)
        tvPlanEmpty = findViewById(R.id.tvPlanEmpty)
        progressCalories = findViewById(R.id.progressCalories)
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
                tvGreeting.text = "Hi, $firstName 👋"

                val goal = (userDoc.get("dailyCalorieGoal") as? Number)?.toInt() ?: 2000

                MealRepository.loadMealsForDate(
                    uid = user.uid,
                    date = requestedDate.toString(),
                    onResult = { meals ->
                        // Ignore stale responses if the user already switched days
                        if (requestedDate == selectedDate) render(goal, meals)
                    },
                    onError = { e ->
                        Toast.makeText(this, "Unable to load meals: ${e.message}", Toast.LENGTH_LONG).show()
                    }
                )
            }
            .addOnFailureListener { e ->
                Toast.makeText(this, "Unable to load profile: ${e.message}", Toast.LENGTH_LONG).show()
            }
    }

    private fun render(goal: Int, meals: List<Meal>) {
        // Only consumed meals count. Planned meals (today or future) never do.
        val consumedMeals = meals.filter { it.status == MealStatus.CONSUMED }
        val consumed = consumedMeals.sumOf { it.kcal }
        val remaining = goal - consumed

        // Consume is only allowed for today and past days, never for future plans.
        val canConsume = !selectedDate.isAfter(LocalDate.now())
        planAdapter.submit(meals, canConsume)
        tvPlanEmpty.visibility = if (meals.isEmpty()) View.VISIBLE else View.GONE

        txtCalorieGoal.text = "${fmt(goal)} kcal"
        txtTotalCalories.text = fmt(consumed)
        txtRemainingCalories.text = fmt(abs(remaining))
        tvRemainingLabel.text = if (remaining >= 0) "kcal left" else "kcal over"

        progressCalories.max = goal.coerceAtLeast(1)
        progressCalories.progress = minOf(consumed, goal).coerceAtLeast(0)

        tvStatus.text = when {
            consumedMeals.isEmpty() -> "Nothing eaten yet"
            remaining < 0 -> "You're over your goal by ${fmt(-remaining)} kcal"
            else -> "${(consumed * 100f / goal.coerceAtLeast(1)).roundToInt()}% of your daily goal"
        }
        tvMealCount.text = "${consumedMeals.size} of ${meals.size} consumed"
    }

    // ---------- Consume a planned meal ----------

    private fun consume(meal: Meal) {
        MealRepository.consumeMeal(meal.id) { result ->
            result.onSuccess { changed ->
                Toast.makeText(
                    this,
                    if (changed) "Consumed ${meal.name}" else "Already consumed",
                    Toast.LENGTH_SHORT
                ).show()
                refresh()
            }.onFailure { e ->
                Toast.makeText(this, "Unable to update meal: ${e.message}", Toast.LENGTH_LONG).show()
                refresh() // re-enables the button
            }
        }
    }

    // ---------- Add unplanned meal (saved as consumed, plan untouched) ----------

    private fun showUnplannedDialog() {
        if (selectedDate.isAfter(LocalDate.now())) {
            Toast.makeText(
                this,
                "You can't log eaten food for a future date",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        val layout = LinearLayout(this)
        layout.orientation = LinearLayout.VERTICAL
        layout.setPadding(50, 20, 50, 0)

        val etName = EditText(this)
        etName.hint = "Food name"
        etName.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
        etName.setSingleLine()

        val spType = Spinner(this)
        spType.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            mealTypes
        )

        val etKcal = EditText(this)
        etKcal.hint = "Calories (kcal)"
        etKcal.inputType = InputType.TYPE_CLASS_NUMBER
        etKcal.setSingleLine()

        layout.addView(etName)
        layout.addView(spType)
        layout.addView(etKcal)

        val dialog = AlertDialog.Builder(this)
            .setTitle("Add unplanned meal")
            .setView(layout)
            .setPositiveButton("Add", null) // overridden below so invalid input keeps it open
            .setNegativeButton("Cancel", null)
            .create()

        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val name = etName.text.toString().trim()
                val kcal = etKcal.text.toString().trim().toIntOrNull()
                val type = spType.selectedItem.toString()

                when {
                    name.isEmpty() ->
                        Toast.makeText(this, "Please enter a food name", Toast.LENGTH_SHORT).show()
                    kcal == null || kcal <= 0 ->
                        Toast.makeText(this, "Calories must be greater than 0", Toast.LENGTH_SHORT).show()
                    else -> {
                        val meal = Meal(
                            date = selectedDate.toString(),
                            mealType = type,
                            name = name,
                            kcal = kcal,
                            status = MealStatus.CONSUMED
                        )
                        MealRepository.addMeal(meal) { result ->
                            result.onSuccess {
                                Toast.makeText(this, "Added $name to $type", Toast.LENGTH_SHORT).show()
                                refresh()
                            }.onFailure { e ->
                                Toast.makeText(this, "Unable to add meal: ${e.message}", Toast.LENGTH_LONG).show()
                            }
                        }
                        dialog.dismiss()
                    }
                }
            }
        }
        dialog.show()
    }

    private fun fmt(value: Int): String = numberFormat.format(value)
}