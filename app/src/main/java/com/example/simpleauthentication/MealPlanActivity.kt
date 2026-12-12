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
import kotlin.math.abs
import kotlin.math.roundToInt

/** Home dashboard: calorie progress for a day, plus that day's meals with Consume buttons. */
class MealPlanActivity : AppCompatActivity() {

    private val numberFormat = NumberFormat.getIntegerInstance(Locale.US)
    private val fullDateFormatter = DateTimeFormatter.ofPattern("MMMM d, yyyy", Locale.ENGLISH)
    private val shortDateFormatter = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.ENGLISH)
    private val shortDateYearFormatter = DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", Locale.ENGLISH)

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
    private lateinit var llPlanEmpty: View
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
            onConsume = { meal -> consume(meal) },
            onCannotConsume = { showCannotConsume() },
            onItemClick = { meal -> openMealInPlanner(meal) }
        )

        setupDateNavigator()

        findViewById<Button>(R.id.btnAddUnplanned).setOnClickListener { openPlannerSearch() }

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
        llPlanEmpty = findViewById(R.id.llPlanEmpty)
        progressCalories = findViewById(R.id.progressCalories)
    }

    // ---------- Open the Plan Meals page ----------

    /** "+ Add Meal": opens Plan Meals on the selected date with the search bar focused. */
    private fun openPlannerSearch() {
        val intent = Intent(this, LogMealActivity::class.java)
        intent.putExtra("date", selectedDate.toString())
        intent.putExtra("focusSearch", true)
        startActivity(intent)
    }

    /** Opens Plan Meals on the meal's date with that card highlighted (edit icon opens the sheet). */
    private fun openMealInPlanner(meal: Meal) {
        val intent = Intent(this, LogMealActivity::class.java)
        intent.putExtra("date", meal.date)
        intent.putExtra("mealType", meal.mealType)
        intent.putExtra("mealId", meal.id)
        startActivity(intent)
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
                        AppToast.error(this, "Unable to load meals: ${e.message}")
                    }
                )
            }
            .addOnFailureListener { e ->
                AppToast.error(this, "Unable to load profile: ${e.message}")
            }
    }

    private fun render(goal: Int, meals: List<Meal>) {
        // Only consumed meals count. Planned meals (today or future) never do.
        val consumedMeals = meals.filter { it.status == MealStatus.CONSUMED }
        val consumed = consumedMeals.sumOf { it.kcal }
        val remaining = goal - consumed


        // Consume is only allowed on today's date.
        val canConsume = selectedDate == LocalDate.now()
        planAdapter.submit(meals, canConsume)
        llPlanEmpty.visibility = if (meals.isEmpty()) View.VISIBLE else View.GONE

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
                if (changed) AppToast.success(this, "Consumed ${meal.name}")
                else AppToast.warning(this, "Already consumed")
                refresh()
            }.onFailure { e ->
                AppToast.error(this, "Unable to update meal: ${e.message}")
                refresh() // re-enables the button
            }
        }
    }

    private fun showCannotConsume() {
        val date = selectedDate.format(fullDateFormatter)
        val message = if (selectedDate.isAfter(LocalDate.now())) {
            "This meal is planned for $date. You can mark it as consumed once that day arrives."
        } else {
            "This meal was planned for $date. Meals can only be marked as consumed on the day itself."
        }
        AppDialog.notice(this, "🗓️", "Can't consume this meal", message)
    }
    private fun fmt(value: Int): String = numberFormat.format(value)
}