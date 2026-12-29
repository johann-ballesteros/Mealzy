package com.mealzy.app.ui.home

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.ImageButton
import android.widget.ProgressBar
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import com.mealzy.app.R
import com.mealzy.app.data.Meal
import com.mealzy.app.ui.Router
import com.mealzy.app.ui.common.AppDialog
import com.mealzy.app.ui.common.AppToast
import com.mealzy.app.ui.common.BottomNav
import com.mealzy.app.ui.common.DayPicker
import com.mealzy.app.ui.common.MealListView
import com.mealzy.app.ui.common.Motion
import com.mealzy.app.ui.common.collectWhileStarted
import com.mealzy.app.ui.common.dayTitle
import com.mealzy.app.ui.common.formatFullDate
import com.mealzy.app.ui.common.formatGrams
import com.mealzy.app.ui.common.formatInt
import com.mealzy.app.ui.common.padForSystemBars
import com.mealzy.app.ui.common.parseDateOrNull
import com.mealzy.app.ui.common.screenViewModel
import com.mealzy.app.ui.planner.PlannerActivity
import java.time.LocalDate
import kotlin.math.abs

/** Home dashboard: calorie progress for a day, plus that day's meals with Consume buttons. */
class HomeActivity : AppCompatActivity() {

    // Optional "date" extra (yyyy-MM-dd), e.g. from History; defaults to today.
    private val viewModel by screenViewModel {
        HomeViewModel(it.meals, it.users, parseDateOrNull(intent.getStringExtra("date")))
    }

    private val quotes = listOf(
        "Small steps every day add up to big results.",
        "Progress, not perfection.",
        "Eat well, feel well, live well.",
        "Consistency beats intensity.",
        "Today's choices are tomorrow's energy.",
        "You don't have to be perfect, just keep going.",
        "Nourish your body, it's doing a lot for you."
    )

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
    private var animate = true
    private lateinit var mealList: MealListView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_home)
        padForSystemBars()
        bindViews()
        animate = savedInstanceState == null // not again after a rotation

        findViewById<TextView>(R.id.tvQuote).text =
            quotes[LocalDate.now().dayOfYear % quotes.size]

        mealList = MealListView(
            container = findViewById(R.id.llPlan),
            manage = false,
            onConsume = viewModel::consume,
            onCannotConsume = { showCannotConsume() },
            onItemClick = { meal -> openMealInPlanner(meal) }
        )

        val dayPicker = DayPicker(this, viewModel::selectDate)
        findViewById<ImageButton>(R.id.btnPrevDay).setOnClickListener { viewModel.moveDays(-1) }
        findViewById<ImageButton>(R.id.btnNextDay).setOnClickListener { viewModel.moveDays(1) }
        findViewById<View>(R.id.btnPickDate).setOnClickListener {
            dayPicker.show(viewModel.state.value.date)
        }
        findViewById<Button>(R.id.btnAddUnplanned).setOnClickListener { openPlannerSearch() }
        BottomNav.setup(this, BottomNav.Tab.MEAL_PLAN)

        collectWhileStarted(viewModel.state, ::render)
        collectWhileStarted(viewModel.events, ::onEvent)
    }

    override fun onStart() {
        super.onStart()
        Router.requireSignIn(this)
        viewModel.refreshToday()
    }

    override fun onResume() {
        super.onResume()
        AppToast.showPending(this)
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

    /** "+ Add Meal": opens Plan Meals on the selected date with the search bar focused. */
    private fun openPlannerSearch() {
        val intent = Intent(this, PlannerActivity::class.java)
        intent.putExtra("date", viewModel.state.value.date.toString())
        intent.putExtra("focusSearch", true)
        startActivity(intent)
    }

    /** Opens Plan Meals on the meal's date with that card highlighted (edit icon opens the sheet). */
    private fun openMealInPlanner(meal: Meal) {
        val intent = Intent(this, PlannerActivity::class.java)
        intent.putExtra("date", meal.date)
        intent.putExtra("mealType", meal.mealType)
        intent.putExtra("mealId", meal.id)
        startActivity(intent)
    }

    private fun render(state: HomeUiState) {
        tvDayLabel.text = dayTitle(state.date, state.today)
        txtCurrentDate.text = formatFullDate(state.date)
        Motion.slideToDay(findViewById(R.id.llDay), state.date)

        val day = state.day ?: return // keeps the last day on screen while the next one loads
        val remaining = day.remainingKcal

        tvGreeting.text = "Hi, ${day.firstName} 👋"
        mealList.submit(state.date, day.meals, state.canConsume)
        llPlanEmpty.isVisible = day.meals.isEmpty()

        txtCalorieGoal.text = "${formatInt(day.goal)} kcal"
        Motion.countTo(txtTotalCalories, day.consumedKcal, animate = animate)
        Motion.countTo(txtRemainingCalories, abs(remaining), start = day.goal, animate = animate)
        tvRemainingLabel.text = if (remaining >= 0) "kcal left" else "kcal over"

        progressCalories.max = day.goal.coerceAtLeast(1)
        Motion.fillTo(progressCalories, minOf(day.consumedKcal, day.goal).coerceAtLeast(0), animate)
        animate = true

        tvStatus.text = when {
            day.consumedCount == 0 -> "Nothing eaten yet"
            remaining < 0 -> "You're over your goal by ${formatInt(-remaining)} kcal"
            else -> "${day.percentOfGoal}% of your daily goal"
        }
        renderMacros(day)
        tvMealCount.text = "${day.consumedCount} of ${day.meals.size} consumed"
    }

    private fun renderMacros(day: HomeUiState.Day) {
        fun show(id: Int, grams: Double?) {
            findViewById<TextView>(id).text = grams?.let(::formatGrams) ?: "—"
        }
        show(R.id.tvMacroProtein, day.macros?.protein)
        show(R.id.tvMacroCarbs, day.macros?.carbs)
        show(R.id.tvMacroFat, day.macros?.fat)

        val missing = day.mealsWithoutMacros
        findViewById<TextView>(R.id.tvMacroNote).apply {
            isVisible = missing > 0
            text = when {
                day.macros == null -> "No protein, carbs or fat data for these meals"
                missing == 1 -> "1 meal has no data and isn't counted here"
                else -> "$missing meals have no data and aren't counted here"
            }
        }
    }

    private fun onEvent(event: HomeEvent) = when (event) {
        is HomeEvent.Consumed ->
            AppToast.show(this, AppToast.Type.CONSUMED, "Meal consumed", event.name)
        is HomeEvent.ConsumeFailed -> {
            render(viewModel.state.value) // enables the button again
            AppToast.error(this, "Couldn't update the meal", event.cause.message)
        }
        is HomeEvent.LoadFailed ->
            AppToast.error(this, "Couldn't load ${event.what}", event.cause.message)
    }

    private fun showCannotConsume() {
        val state = viewModel.state.value
        val date = formatFullDate(state.date)
        val message = if (state.date.isAfter(state.today)) {
            "This meal is planned for $date. You can mark it as consumed once that day arrives."
        } else {
            "This meal was planned for $date. Meals can only be marked as consumed on the day itself."
        }
        AppDialog.notice(this, R.drawable.ic_calendar, "Can't consume this meal", message)
    }
}
