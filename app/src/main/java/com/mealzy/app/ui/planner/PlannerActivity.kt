package com.mealzy.app.ui.planner

import android.app.Dialog
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.mealzy.app.R
import com.mealzy.app.data.FoodItem
import com.mealzy.app.data.Meal
import com.mealzy.app.data.MealTypes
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
import com.mealzy.app.ui.common.formatMonthDay
import com.mealzy.app.ui.common.parseDateOrNull
import com.mealzy.app.ui.common.screenViewModel
import kotlin.math.roundToInt

/** Meal PLANNING page: choose a date, then add / edit / delete meals for it. */
class PlannerActivity : AppCompatActivity() {

    private class TypeTile(
        val circle: TextView,
        val label: TextView,
        val tintRes: Int,
        val accentRes: Int
    )

    private val viewModel by screenViewModel {
        PlannerViewModel(
            it.meals, it.onlineFoods, it.isOnline,
            initialDate = parseDateOrNull(intent.getStringExtra("date")),
            initialType = intent.getStringExtra("mealType")
        )
    }

    /** Set when arriving from Home: that meal's card is scrolled into view and outlined once. */
    private var highlightMealId: String? = null

    private var shownType: String? = null
    private lateinit var typeTiles: Map<String, TypeTile>
    private lateinit var foodAdapter: FoodAdapter
    private lateinit var suggestionAdapter: SuggestionAdapter
    private lateinit var mealList: MealListView
    private lateinit var svLog: ScrollView
    private lateinit var etSearchFood: EditText
    private lateinit var rvSuggestions: RecyclerView

    /** The open sheet or dialog, if any. */
    private var sheet: Dialog? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_planner)
        padForHeader()

        svLog = findViewById(R.id.svLog)
        etSearchFood = findViewById(R.id.etSearchFood)
        rvSuggestions = findViewById(R.id.rvSuggestions)

        setupCategories()
        setupFoods()
        setupSearch()
        setupDateNavigator()
        mealList = MealListView(
            container = findViewById(R.id.llPlanned),
            manage = true,
            onEdit = ::showEditSheet,
            onDelete = ::confirmDelete
        )
        findViewById<Button>(R.id.btnAddFood).setOnClickListener { showCustomMeal() }
        BottomNav.setup(this, BottomNav.Tab.LOG_MEAL)

        // Only when arriving, not again after a rotation.
        if (savedInstanceState == null) {
            highlightMealId = intent.getStringExtra("mealId")
            if (intent.getBooleanExtra("focusSearch", false)) focusSearchBar()
        }

        collectWhileStarted(viewModel.state, ::render)
        collectWhileStarted(viewModel.dayMeals) { it?.let(::renderMeals) }
        collectWhileStarted(viewModel.events, ::onEvent)
    }

    override fun onStart() {
        super.onStart()
        Router.requireSignIn(this)
        viewModel.refreshToday()
    }

    override fun onDestroy() {
        sheet?.dismiss()
        super.onDestroy()
    }

    /** The green header runs under the status bar, so the top inset goes on it, not on the root. */
    private fun padForHeader() {
        val header = findViewById<View>(R.id.flLogHeader)
        val headerTop = header.paddingTop
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, 0, bars.right, bars.bottom)
            header.setPadding(
                header.paddingLeft, headerTop + bars.top, header.paddingRight, header.paddingBottom
            )
            insets
        }
        // White status bar icons stay readable on the green.
        WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = false
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).roundToInt()

    /** Puts the cursor in the search bar and opens the keyboard. */
    private fun focusSearchBar() {
        etSearchFood.post {
            etSearchFood.requestFocus()
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showSoftInput(etSearchFood, InputMethodManager.SHOW_IMPLICIT)
        }
    }

    // ---------- Setup ----------

    private fun setupDateNavigator() {
        val dayPicker = DayPicker(this, viewModel::selectDate)
        findViewById<View>(R.id.btnLogPrevDay).setOnClickListener { viewModel.moveDays(-1) }
        findViewById<View>(R.id.btnLogNextDay).setOnClickListener { viewModel.moveDays(1) }
        findViewById<View>(R.id.btnLogPickDate).setOnClickListener {
            dayPicker.show(viewModel.state.value.date)
        }
    }

    private fun setupFoods() {
        foodAdapter = FoodAdapter(::showQuantitySheet)
        val rvFoods = findViewById<RecyclerView>(R.id.rvFoods)
        rvFoods.layoutManager = LinearLayoutManager(this)
        rvFoods.adapter = foodAdapter
        findViewById<Button>(R.id.btnLoadMoreFoods).setOnClickListener { viewModel.showMoreFoods() }
    }

    private fun setupSearch() {
        suggestionAdapter = SuggestionAdapter { suggestion ->
            viewModel.hideSuggestions()
            hideKeyboard()
            showQuantitySheet(suggestion.food)
        }
        rvSuggestions.layoutManager = LinearLayoutManager(this)
        rvSuggestions.adapter = suggestionAdapter

        etSearchFood.doAfterTextChanged { viewModel.search(it.toString()) }
        etSearchFood.setOnEditorActionListener { _, actionId, _ ->
            val search = actionId == EditorInfo.IME_ACTION_SEARCH
            if (search) hideKeyboard()
            search
        }
    }

    private fun setupCategories() {
        typeTiles = mapOf(
            MealTypes.BREAKFAST to TypeTile(
                findViewById(R.id.circleBreakfast), findViewById(R.id.labelBreakfast),
                R.color.mealzy_amber_tint, R.color.mealzy_amber
            ),
            MealTypes.LUNCH to TypeTile(
                findViewById(R.id.circleLunch), findViewById(R.id.labelLunch),
                R.color.mealzy_mint, R.color.mealzy_green
            ),
            MealTypes.DINNER to TypeTile(
                findViewById(R.id.circleDinner), findViewById(R.id.labelDinner),
                R.color.mealzy_teal_tint, R.color.mealzy_teal
            ),
            MealTypes.SNACKS to TypeTile(
                findViewById(R.id.circleSnacks), findViewById(R.id.labelSnacks),
                R.color.mealzy_coral_tint, R.color.mealzy_coral
            )
        )

        mapOf(
            MealTypes.BREAKFAST to R.id.btnBreakfast,
            MealTypes.LUNCH to R.id.btnLunch,
            MealTypes.DINNER to R.id.btnDinner,
            MealTypes.SNACKS to R.id.btnSnacks
        ).forEach { (type, id) ->
            findViewById<View>(id).setOnClickListener { viewModel.selectType(type) }
        }
    }

    /**
     * Selected type gets a ring in its accent colour drawn INSIDE the circle (as a foreground),
     * so nothing grows past the view bounds and the border can't be clipped.
     */
    private fun highlightCategory(selectedType: String) {
        typeTiles.forEach { (type, tile) ->
            val selected = type == selectedType
            val justChosen = selected && shownType != null && shownType != type
            if (justChosen) Motion.growIn(tile.circle, from = 0.85f)
            val accent = ContextCompat.getColor(this, tile.accentRes)

            (tile.label.parent as View).isSelected = selected // screen readers say it
            tile.circle.backgroundTintList =
                ColorStateList.valueOf(ContextCompat.getColor(this, tile.tintRes))
            tile.circle.foreground = if (selected) {
                GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setStroke(dp(3), accent)
                }
            } else {
                null
            }

            tile.label.setTextColor(
                ContextCompat.getColor(this, if (selected) R.color.mealzy_text else R.color.mealzy_muted)
            )
            tile.label.setTypeface(null, if (selected) Typeface.BOLD else Typeface.NORMAL)
        }
        shownType = selectedType
    }

    // ---------- Rendering ----------

    private fun render(state: PlannerUiState) {
        findViewById<TextView>(R.id.tvLogDayLabel).text = dayTitle(state.date, state.today)
        findViewById<TextView>(R.id.tvLogDate).text = formatFullDate(state.date)
        Motion.slideToDay(findViewById(R.id.llLogDay), state.date)
        findViewById<TextView>(R.id.tvRecentTitle).text = "Meals for ${formatMonthDay(state.date)}"
        highlightCategory(state.mealType)

        foodAdapter.submit(state.foods)
        findViewById<View>(R.id.btnLoadMoreFoods).isVisible = state.hasMoreFoods

        suggestionAdapter.submit(state.suggestions)
        rvSuggestions.visibility = if (state.suggestions.isEmpty()) View.GONE else View.VISIBLE
        renderSearchStatus(state)
    }

    private fun renderSearchStatus(state: PlannerUiState) {
        val found = state.suggestions.size
        val status = when {
            found > 0 -> resources.getQuantityString(R.plurals.foods_found, found, found)
            state.noMatches -> getString(R.string.no_foods_found)
            else -> ""
        }
        findViewById<TextView>(R.id.tvSearchStatus).apply {
            isVisible = status.isNotEmpty()
            if (text.toString() != status) text = status // set only on a change: it is read aloud
            minHeight = if (state.noMatches) dp(48) else 0
            setOnClickListener { showCustomMeal(state.query) }
            isClickable = state.noMatches
        }
    }

    private fun renderMeals(day: DayMeals) {
        mealList.highlightId = highlightMealId
        mealList.submit(day.date, day.meals)
        findViewById<View>(R.id.tvRecentEmpty).isVisible = day.meals.isEmpty()
        scrollToHighlighted()
    }

    /** Scrolls the card opened from Home into view once; later changes draw it normally. */
    private fun scrollToHighlighted() {
        val row = highlightMealId?.let(mealList::viewFor) ?: return
        highlightMealId = null

        row.post {
            val rect = Rect()
            row.getDrawingRect(rect)
            svLog.offsetDescendantRectToMyCoords(row, rect)
            svLog.smoothScrollTo(0, (rect.top - dp(140)).coerceAtLeast(0))
        }
    }

    private fun onEvent(event: PlannerEvent) = when (event) {
        is PlannerEvent.Planned -> AppToast.show(
            this, AppToast.Type.PLANNED, "Added to ${event.mealType}", event.name
        )
        PlannerEvent.Deleted -> AppToast.show(this, AppToast.Type.DELETED, "Meal deleted")
        is PlannerEvent.Updated -> {
            editSheetOf(event.mealId)?.dismiss()
            AppToast.show(this, AppToast.Type.UPDATED, "Meal updated")
        }
        is PlannerEvent.UpdateFailed -> {
            editSheetOf(event.mealId)?.onSaveFailed()
            AppToast.error(this, "Couldn't save the change", event.cause.message, over = sheet)
        }
        is PlannerEvent.PlanFailed ->
            AppToast.error(this, "Couldn't add the meal", event.cause.message)
        is PlannerEvent.DeleteFailed ->
            AppToast.error(this, "Couldn't delete the meal", event.cause.message)
        is PlannerEvent.LoadFailed ->
            AppToast.error(this, "Couldn't load your meals", event.cause.message)
    }

    // ---------- Sheets and dialogs ----------

    private fun open(newSheet: Dialog) {
        sheet?.dismiss()
        sheet = newSheet
        newSheet.show()
    }

    /** The open edit sheet, if it is the one of this meal. */
    private fun editSheetOf(mealId: String): EditMealSheet? =
        (sheet as? EditMealSheet)?.takeIf { it.meal.id == mealId }

    private fun showCustomMeal(name: String = "") =
        open(customMealDialog(this, viewModel.state.value.mealType, name, viewModel::plan))

    private fun showQuantitySheet(food: FoodItem) =
        open(QuantitySheet(this, food, viewModel.state.value.mealType, viewModel::plan))

    private fun showEditSheet(meal: Meal) = open(
        EditMealSheet(
            this, meal,
            onSave = { name, kcal, type -> viewModel.update(meal, name, kcal, type) },
            onDelete = { confirmDelete(meal) }
        )
    )

    private fun confirmDelete(meal: Meal) = AppDialog.confirmDelete(
        this, "Delete meal?", "\"${meal.name}\" will be removed from your plan."
    ) { viewModel.delete(meal) }

    private fun hideKeyboard() {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(etSearchFood.windowToken, 0)
    }
}
