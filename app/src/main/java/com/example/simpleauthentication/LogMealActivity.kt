package com.example.simpleauthentication

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.widget.doAfterTextChanged
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.datepicker.MaterialDatePicker
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/** Meal PLANNING page: choose a date, then add / edit / delete meals for it. */
class LogMealActivity : AppCompatActivity() {

    private enum class QuantityMode { SERVINGS, GRAMS }

    private class TypeTile(
        val circle: TextView,
        val label: TextView,
        val tintRes: Int,
        val accentRes: Int
    )

    private val mealTypes = listOf("Breakfast", "Lunch", "Dinner", "Snacks")

    private val fullDateFormatter = DateTimeFormatter.ofPattern("MMMM d, yyyy", Locale.ENGLISH)
    private val shortDateFormatter = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.ENGLISH)
    private val shortDateYearFormatter = DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", Locale.ENGLISH)

    private lateinit var selectedType: String
    private var selectedDate: LocalDate = LocalDate.now()

    /** Set when arriving from Home: that meal's card is scrolled into view and outlined once. */
    private var highlightMealId: String? = null

    private lateinit var typeTiles: Map<String, TypeTile>
    private lateinit var foodAdapter: FoodAdapter
    private lateinit var planAdapter: PlanAdapter
    private lateinit var svLog: ScrollView

    // Popular foods: shown a page at a time, "Load more" reveals the next page.
    private val foodPageSize = 6
    private var foodResults: List<FoodItem> = emptyList()
    private var foodLimit = foodPageSize
    private lateinit var btnLoadMore: Button

    // Search + live suggestions
    private lateinit var etSearchFood: EditText
    private lateinit var suggestionAdapter: SuggestionAdapter
    private lateinit var rvSuggestions: RecyclerView
    private lateinit var tvRecentEmpty: TextView
    private val handler = Handler(Looper.getMainLooper())
    private var suggestRunnable: Runnable? = null
    private var suggestToken = 0

    private var quantitySheet: BottomSheetDialog? = null
    private var editSheet: BottomSheetDialog? = null

    // Blocks a second save while one is still in flight.
    private var isSaving = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_log_meal)

        // The green header runs under the status bar, so the top inset goes on the header
        // instead of the root. White status bar icons stay readable on the green.
        val header = findViewById<View>(R.id.flLogHeader)
        val headerTop = header.paddingTop
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, 0, systemBars.right, systemBars.bottom)
            header.setPadding(
                header.paddingLeft,
                headerTop + systemBars.top,
                header.paddingRight,
                header.paddingBottom
            )
            insets
        }
        WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = false

        selectedType = intent.getStringExtra("mealType")
            ?.takeIf { it in mealTypes } ?: "Breakfast"
        intent.getStringExtra("date")
            ?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            ?.let { selectedDate = it }
        highlightMealId = intent.getStringExtra("mealId")

        svLog = findViewById(R.id.svLog)
        btnLoadMore = findViewById(R.id.btnLoadMoreFoods)
        etSearchFood = findViewById(R.id.etSearchFood)
        tvRecentEmpty = findViewById(R.id.tvRecentEmpty)

        setupCategories()
        setupFoodList()
        setupSuggestions()
        setupPlannedList()
        setupDateNavigator()
        setupCustomFood()
        BottomNav.setup(this, BottomNav.Tab.LOG_MEAL)

        updateDateHeader()
        refreshPlanned()

        // Arriving from Home's "+ Add Meal": jump straight into the search bar.
        if (intent.getBooleanExtra("focusSearch", false)) {
            focusSearchBar()
        }
    }

    override fun onDestroy() {
        suggestRunnable?.let { handler.removeCallbacks(it) }
        quantitySheet?.dismiss()
        editSheet?.dismiss()
        super.onDestroy()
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

    // ---------- Date selector ----------

    private fun setupDateNavigator() {
        findViewById<View>(R.id.btnLogPrevDay).setOnClickListener {
            selectedDate = selectedDate.minusDays(1)
            onDateChanged()
        }
        findViewById<View>(R.id.btnLogNextDay).setOnClickListener {
            selectedDate = selectedDate.plusDays(1)
            onDateChanged()
        }
        findViewById<View>(R.id.btnLogPickDate).setOnClickListener { showDatePicker() }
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
            onDateChanged()
        }
        picker.show(supportFragmentManager, "planDatePicker")
    }

    private fun onDateChanged() {
        updateDateHeader()
        refreshPlanned()
    }

    /** Same wording as Home: "Today" / "Thu, Dec 10" on top, full date underneath. */
    private fun updateDateHeader() {
        val today = LocalDate.now()
        val full = selectedDate.format(fullDateFormatter)

        findViewById<TextView>(R.id.tvLogDayLabel).text = when {
            selectedDate == today -> "Today"
            selectedDate.year == today.year -> selectedDate.format(shortDateFormatter)
            else -> selectedDate.format(shortDateYearFormatter)
        }
        findViewById<TextView>(R.id.tvLogDate).text = full
        findViewById<TextView>(R.id.tvRecentTitle).text = "Meals for $full"
    }

    // ---------- Meal types ----------

    private fun setupCategories() {
        typeTiles = mapOf(
            "Breakfast" to TypeTile(
                findViewById(R.id.circleBreakfast), findViewById(R.id.labelBreakfast),
                R.color.mealzy_amber_tint, R.color.mealzy_amber
            ),
            "Lunch" to TypeTile(
                findViewById(R.id.circleLunch), findViewById(R.id.labelLunch),
                R.color.mealzy_mint, R.color.mealzy_green
            ),
            "Dinner" to TypeTile(
                findViewById(R.id.circleDinner), findViewById(R.id.labelDinner),
                R.color.mealzy_teal_tint, R.color.mealzy_teal
            ),
            "Snacks" to TypeTile(
                findViewById(R.id.circleSnacks), findViewById(R.id.labelSnacks),
                R.color.mealzy_coral_tint, R.color.mealzy_coral
            )
        )

        mapOf(
            "Breakfast" to R.id.btnBreakfast,
            "Lunch" to R.id.btnLunch,
            "Dinner" to R.id.btnDinner,
            "Snacks" to R.id.btnSnacks
        ).forEach { (type, id) ->
            findViewById<View>(id).setOnClickListener {
                selectedType = type
                highlightCategory()
            }
        }
        highlightCategory()
    }

    /**
     * Selected type gets a ring in its accent colour drawn INSIDE the circle (as a foreground),
     * so nothing grows past the view bounds and the border can't be clipped. No scaling.
     */
    private fun highlightCategory() {
        typeTiles.forEach { (type, tile) ->
            val selected = type == selectedType
            val accent = ContextCompat.getColor(this, tile.accentRes)

            tile.circle.backgroundTintList =
                ColorStateList.valueOf(ContextCompat.getColor(this, tile.tintRes))
            tile.circle.scaleX = 1f
            tile.circle.scaleY = 1f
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
    }

    // ---------- Popular foods (local, per serving, paged) ----------

    private fun setupFoodList() {
        foodAdapter = FoodAdapter { food -> showQuantitySheet(food, QuantityMode.SERVINGS) }

        val rvFoods = findViewById<RecyclerView>(R.id.rvFoods)
        rvFoods.layoutManager = LinearLayoutManager(this)
        rvFoods.adapter = foodAdapter

        btnLoadMore.setOnClickListener {
            foodLimit += foodPageSize
            showFoods()
        }

        foodResults = FoodRepository.search("")
        foodLimit = foodPageSize
        showFoods()
    }

    /** Shows the first [foodLimit] results; the button stays until everything is visible. */
    private fun showFoods() {
        foodAdapter.submit(foodResults.take(foodLimit))
        btnLoadMore.visibility = if (foodResults.size > foodLimit) View.VISIBLE else View.GONE
    }

    // ---------- Live suggestions (local now, USDA after a short pause) ----------

    private fun setupSuggestions() {
        suggestionAdapter = SuggestionAdapter { s ->
            hideSuggestions()
            hideKeyboard()
            showQuantitySheet(
                s.food,
                if (s.online) QuantityMode.GRAMS else QuantityMode.SERVINGS
            )
        }

        rvSuggestions = findViewById(R.id.rvSuggestions)
        rvSuggestions.layoutManager = LinearLayoutManager(this)
        rvSuggestions.adapter = suggestionAdapter

        etSearchFood.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                hideKeyboard()
                true
            } else {
                false
            }
        }

        etSearchFood.doAfterTextChanged { text ->
            val query = text?.toString().orEmpty().trim()

            // Popular Foods list keeps filtering as you type (back to the first page).
            foodResults = FoodRepository.search(query)
            foodLimit = foodPageSize
            showFoods()

            // Cancel any pending online lookup and invalidate in-flight ones.
            suggestRunnable?.let { handler.removeCallbacks(it) }
            val token = ++suggestToken

            if (query.length < 2) {
                hideSuggestions()
                return@doAfterTextChanged
            }

            val local = FoodRepository.search(query).take(4).map { Suggestion(it, false) }
            showSuggestions(local)

            // Online suggestions are best-effort: skip silently when offline or on error.
            if (query.length >= 3 && NetworkUtils.isOnline(this)) {
                val run = Runnable {
                    FoodApiRepository.search(
                        query = query,
                        pageSize = 6,
                        onResult = { items ->
                            if (token == suggestToken && !isFinishing && !isDestroyed) {
                                showSuggestions(local + items.take(5).map { Suggestion(it, true) })
                            }
                        },
                        onError = { /* ignore: suggestions are optional */ }
                    )
                }
                suggestRunnable = run
                handler.postDelayed(run, 400)
            }
        }
    }

    private fun showSuggestions(list: List<Suggestion>) {
        suggestionAdapter.submit(list)
        rvSuggestions.visibility = if (list.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun hideSuggestions() {
        suggestRunnable?.let { handler.removeCallbacks(it) }
        suggestToken++
        rvSuggestions.visibility = View.GONE
    }

    private fun hideKeyboard() {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(etSearchFood.windowToken, 0)
    }

    // ---------- Quantity bottom sheet (grams / servings with live kcal) ----------

    private fun showQuantitySheet(food: FoodItem, mode: QuantityMode) {
        if (isFinishing || isDestroyed) return
        quantitySheet?.dismiss()

        val grams = mode == QuantityMode.GRAMS
        val minAmount = if (grams) 1.0 else 0.25
        val maxAmount = if (grams) 5000.0 else 20.0
        val maxCount = 20
        val displayName = if (grams) food.name.removeSuffix(" (100 g)") else food.name

        val sheet = BottomSheetDialog(this)
        val view = layoutInflater.inflate(R.layout.sheet_quantity, null)
        sheet.setContentView(view)
        quantitySheet = sheet

        val tvTitle = view.findViewById<TextView>(R.id.tvQtyTitle)
        val tvFood = view.findViewById<TextView>(R.id.tvQtyFood)
        val tvBase = view.findViewById<TextView>(R.id.tvQtyBase)
        val tvAmountLabel = view.findViewById<TextView>(R.id.tvQtyAmountLabel)
        val etAmount = view.findViewById<EditText>(R.id.etQtyAmount)
        val llQtyRow = view.findViewById<LinearLayout>(R.id.llQtyRow)
        val btnMinus = view.findViewById<TextView>(R.id.btnQtyMinus)
        val btnPlus = view.findViewById<TextView>(R.id.btnQtyPlus)
        val tvCount = view.findViewById<TextView>(R.id.tvQtyCount)
        val tvPreview = view.findViewById<TextView>(R.id.tvQtyPreview)
        val tvBreakdown = view.findViewById<TextView>(R.id.tvQtyBreakdown)
        val btnAdd = view.findViewById<Button>(R.id.btnQtyAdd)

        tvTitle.text = "Plan for $selectedType"
        tvFood.text = displayName
        tvBase.text = if (grams) "${food.kcal} kcal per 100 g" else "${food.kcal} kcal per serving"
        tvAmountLabel.text = if (grams) "Amount (grams)" else "Servings"
        etAmount.hint = if (grams) "100" else "1"
        etAmount.setText(if (grams) "100" else "1")
        etAmount.setSelection(etAmount.text.length)

        // Quantity stepper is only for gram-based foods ("how many of this portion").
        var count = 1
        llQtyRow.visibility = if (grams) View.VISIBLE else View.GONE

        fun parseAmount(): Double? =
            etAmount.text.toString().trim().replace(',', '.').toDoubleOrNull()

        fun totalKcal(amount: Double): Int {
            val one = if (grams) food.kcal * amount / 100.0 else food.kcal * amount
            return (one * count).roundToInt()
        }

        fun update() {
            tvCount.text = count.toString()
            val amount = parseAmount()

            if (amount == null || amount < minAmount || amount > maxAmount) {
                tvPreview.text = "= 0 kcal"
                tvBreakdown.text =
                    "Enter ${formatQty(minAmount)} to ${formatQty(maxAmount)}" +
                            if (grams) " g" else " servings"
                btnAdd.isEnabled = false
                return
            }

            val kcal = totalKcal(amount)
            tvPreview.text = "= ${"%,d".format(kcal)} kcal"
            tvBreakdown.text = if (grams) {
                "${formatQty(amount)} g × ${food.kcal} kcal per 100 g" +
                        if (count > 1) " × $count" else ""
            } else {
                "${formatQty(amount)} × ${food.kcal} kcal"
            }
            btnAdd.isEnabled = kcal > 0
        }

        // Quick-pick chips
        val chipValues = if (grams) listOf(50.0, 100.0, 150.0, 200.0) else listOf(0.5, 1.0, 1.5, 2.0)
        listOf(R.id.chipQ1, R.id.chipQ2, R.id.chipQ3, R.id.chipQ4)
            .zip(chipValues)
            .forEach { (id, value) ->
                val chip = view.findViewById<TextView>(id)
                chip.text = if (grams) "${formatQty(value)} g" else formatQty(value)
                chip.setOnClickListener {
                    etAmount.setText(formatQty(value))
                    etAmount.setSelection(etAmount.text.length)
                }
            }

        btnMinus.setOnClickListener {
            if (count > 1) { count--; update() }
        }
        btnPlus.setOnClickListener {
            if (count < maxCount) { count++; update() }
        }
        etAmount.doAfterTextChanged { update() }

        btnAdd.setOnClickListener {
            val amount = parseAmount() ?: return@setOnClickListener
            if (amount < minAmount || amount > maxAmount) return@setOnClickListener
            val kcal = totalKcal(amount)
            if (kcal <= 0) {
                Toast.makeText(this, "Calories must be greater than 0", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            val name = if (grams) {
                val base = "$displayName (${formatQty(amount)} g)"
                if (count > 1) "$base × $count" else base
            } else {
                if (amount == 1.0) food.name else "${food.name} × ${formatQty(amount)}"
            }

            planMeal(name, kcal)
            sheet.dismiss()
        }

        sheet.setOnShowListener {
            // Let the sheet's own rounded background (bg_sheet) show, and open fully.
            sheet.findViewById<FrameLayout>(com.google.android.material.R.id.design_bottom_sheet)
                ?.let {
                    it.setBackgroundColor(Color.TRANSPARENT)
                    BottomSheetBehavior.from(it).apply {
                        skipCollapsed = true
                        state = BottomSheetBehavior.STATE_EXPANDED
                    }
                }
        }

        update()
        sheet.show()
    }

    /** 1.0 -> "1", 1.5 -> "1.5", 0.25 -> "0.25" */
    private fun formatQty(value: Double): String =
        String.format(Locale.US, "%.2f", value).trimEnd('0').trimEnd('.')

    // ---------- Meals for the selected date ----------

    private fun setupPlannedList() {
        planAdapter = PlanAdapter(
            container = findViewById(R.id.llPlanned),
            manage = true,
            onEdit = { meal -> showEditSheet(meal) },
            onDelete = { meal -> confirmDelete(meal) }
        )
    }

    private fun refreshPlanned() {
        val requestedDate = selectedDate
        MealRepository.getMealsForDate(
            date = requestedDate.toString(),
            onResult = { meals ->
                // Ignore stale responses if the user already switched days.
                if (requestedDate == selectedDate) {
                    planAdapter.highlightId = highlightMealId
                    planAdapter.submit(meals)
                    tvRecentEmpty.visibility = if (meals.isEmpty()) View.VISIBLE else View.GONE
                    scrollToHighlighted()
                }
            },
            onError = { e ->
                Toast.makeText(this, "Unable to load meals: ${e.message}", Toast.LENGTH_LONG).show()
            }
        )
    }

    /** Scrolls the card opened from Home into view once; later refreshes draw it normally. */
    private fun scrollToHighlighted() {
        val id = highlightMealId ?: return
        val row = planAdapter.viewFor(id) ?: return

        highlightMealId = null
        planAdapter.highlightId = null

        row.post {
            val rect = Rect()
            row.getDrawingRect(rect)
            svLog.offsetDescendantRectToMyCoords(row, rect)
            svLog.smoothScrollTo(0, (rect.top - dp(140)).coerceAtLeast(0))
        }
    }

    private fun confirmDelete(meal: Meal) {
        AlertDialog.Builder(this)
            .setTitle("Delete meal?")
            .setMessage(meal.name)
            .setPositiveButton("Delete") { _, _ -> deleteMeal(meal) }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun deleteMeal(meal: Meal) {
        MealRepository.deleteMeal(meal.id) { result ->
            result.onSuccess {
                Toast.makeText(this, "Meal deleted", Toast.LENGTH_SHORT).show()
                refreshPlanned()
            }.onFailure { e ->
                Toast.makeText(this, "Delete failed: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    // ---------- Edit sheet (name, type, quantity, calories, delete) ----------

    private fun showEditSheet(meal: Meal) {
        if (isFinishing || isDestroyed) return
        editSheet?.dismiss()

        val sheet = BottomSheetDialog(this)
        val view = layoutInflater.inflate(R.layout.sheet_edit_meal, null)
        sheet.setContentView(view)
        sheet.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        editSheet = sheet

        val tvIcon = view.findViewById<TextView>(R.id.tvEditIcon)
        val tvDate = view.findViewById<TextView>(R.id.tvEditDate)
        val tvStatus = view.findViewById<TextView>(R.id.tvEditStatus)
        val etName = view.findViewById<EditText>(R.id.etEditMealName)
        val etKcal = view.findViewById<EditText>(R.id.etEditMealKcal)
        val tvCount = view.findViewById<TextView>(R.id.tvEditQtyCount)
        val btnMinus = view.findViewById<TextView>(R.id.btnEditQtyMinus)
        val btnPlus = view.findViewById<TextView>(R.id.btnEditQtyPlus)
        val tvTotal = view.findViewById<TextView>(R.id.tvEditTotal)
        val tvDelta = view.findViewById<TextView>(R.id.tvEditDelta)
        val btnSave = view.findViewById<Button>(R.id.btnEditSave)
        val btnDelete = view.findViewById<Button>(R.id.btnEditDelete)

        val chips = mapOf(
            "Breakfast" to view.findViewById<TextView>(R.id.chipEditBreakfast),
            "Lunch" to view.findViewById<TextView>(R.id.chipEditLunch),
            "Dinner" to view.findViewById<TextView>(R.id.chipEditDinner),
            "Snacks" to view.findViewById<TextView>(R.id.chipEditSnacks)
        )

        // Header
        tvIcon.text = FoodIcons.emojiFor(meal.name)
        tvDate.text = runCatching {
            LocalDate.parse(meal.date)
                .format(DateTimeFormatter.ofPattern("EEEE, MMM d", Locale.ENGLISH))
        }.getOrDefault(meal.date)
        tvStatus.text = if (meal.status == MealStatus.CONSUMED) "Consumed ✓" else "Planned"

        // Form state. Quantity is a multiplier on the meal's saved calories.
        var qty = 1.0
        var type = meal.mealType.takeIf { it in mealTypes } ?: mealTypes.first()
        var fromStepper = false

        etName.setText(meal.name)
        etKcal.setText(meal.kcal.toString())

        fun parseKcal(): Int? = etKcal.text.toString().trim().toIntOrNull()?.takeIf { it > 0 }

        fun renderChips() {
            chips.forEach { (t, chip) ->
                val selected = t == type
                chip.backgroundTintList = ColorStateList.valueOf(
                    ContextCompat.getColor(this, if (selected) R.color.mealzy_green else R.color.mealzy_mint)
                )
                chip.setTextColor(
                    ContextCompat.getColor(this, if (selected) R.color.white else R.color.mealzy_green)
                )
            }
        }

        fun refresh() {
            tvCount.text = "×${formatQty(qty)}"
            val kcal = parseKcal()
            if (kcal == null) {
                tvTotal.text = "= 0 kcal"
                tvDelta.text = "Enter calories above 0"
                btnSave.isEnabled = false
                return
            }

            tvTotal.text = "= ${"%,d".format(kcal)} kcal"
            val diff = kcal - meal.kcal
            tvDelta.text = when {
                diff == 0 -> "No change from ${"%,d".format(meal.kcal)} kcal"
                diff > 0 -> "+${"%,d".format(diff)} kcal vs. before"
                else -> "${"%,d".format(diff)} kcal vs. before"
            }
            btnSave.isEnabled = etName.text.toString().isNotBlank()
        }

        fun setQty(newQty: Double) {
            qty = newQty.coerceIn(0.25, 20.0)
            fromStepper = true
            val kcal = (meal.kcal * qty).roundToInt().coerceAtLeast(1)
            etKcal.setText(kcal.toString())
            etKcal.setSelection(etKcal.text.length)
            fromStepper = false
            refresh()
        }

        fun snap(value: Double): Double = (value * 4).roundToInt() / 4.0

        chips.forEach { (t, chip) ->
            chip.setOnClickListener {
                type = t
                renderChips()
            }
        }
        btnMinus.setOnClickListener { setQty(snap(qty) - 0.5) }
        btnPlus.setOnClickListener { setQty(snap(qty) + 0.5) }

        // Typing calories by hand keeps the quantity label in step with what was typed.
        etKcal.doAfterTextChanged {
            if (!fromStepper && meal.kcal > 0) {
                parseKcal()?.let { qty = it.toDouble() / meal.kcal }
            }
            refresh()
        }
        etName.doAfterTextChanged { refresh() }

        btnSave.setOnClickListener {
            val name = etName.text.toString().trim()
            val kcal = parseKcal() ?: return@setOnClickListener
            if (name.isEmpty()) return@setOnClickListener

            btnSave.isEnabled = false
            MealRepository.updateMealDetails(meal.id, name, kcal, type) { result ->
                result.onSuccess {
                    Toast.makeText(this, "Meal updated", Toast.LENGTH_SHORT).show()
                    refreshPlanned()
                    sheet.dismiss()
                }.onFailure { e ->
                    btnSave.isEnabled = true
                    Toast.makeText(this, "Update failed: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }

        btnDelete.setOnClickListener {
            sheet.dismiss()
            confirmDelete(meal)
        }

        sheet.setOnShowListener {
            // Let the sheet's own rounded background (bg_sheet) show, and open fully.
            sheet.findViewById<FrameLayout>(com.google.android.material.R.id.design_bottom_sheet)
                ?.let {
                    it.setBackgroundColor(Color.TRANSPARENT)
                    BottomSheetBehavior.from(it).apply {
                        skipCollapsed = true
                        state = BottomSheetBehavior.STATE_EXPANDED
                    }
                }
        }

        renderChips()
        refresh()
        sheet.show()
    }

    // ---------- Planning (saves with status = planned) ----------

    private fun planMeal(name: String, kcal: Int) {
        if (isSaving) return // ignore taps while a save is in flight
        isSaving = true

        val meal = Meal(
            date = selectedDate.toString(),
            mealType = selectedType,
            name = name,
            kcal = kcal,
            status = MealStatus.PLANNED
        )

        MealRepository.addMeal(meal) { result ->
            isSaving = false
            result.onSuccess {
                Toast.makeText(this, "Planned $name for $selectedType", Toast.LENGTH_SHORT).show()
                refreshPlanned()
            }.onFailure { e ->
                Toast.makeText(this, "Unable to plan meal: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    // ---------- Custom meal ----------

    private fun setupCustomFood() {
        findViewById<Button>(R.id.btnAddFood).setOnClickListener {
            showCustomFoodDialog()
        }
    }

    private fun showCustomFoodDialog() {
        val layout = LinearLayout(this)
        layout.orientation = LinearLayout.VERTICAL
        layout.setPadding(50, 20, 50, 0)

        val etName = EditText(this)
        etName.hint = "Food name"
        etName.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
        etName.setSingleLine()

        val etKcal = EditText(this)
        etKcal.hint = "Calories (kcal)"
        etKcal.inputType = InputType.TYPE_CLASS_NUMBER
        etKcal.setSingleLine()

        layout.addView(etName)
        layout.addView(etKcal)

        val dialog = AlertDialog.Builder(this)
            .setTitle("Add custom meal")
            .setView(layout)
            .setPositiveButton("Add", null) // overridden below so invalid input keeps it open
            .setNegativeButton("Cancel", null)
            .create()

        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val name = etName.text.toString().trim()
                val kcal = etKcal.text.toString().trim().toIntOrNull()

                when {
                    name.isEmpty() ->
                        Toast.makeText(this, "Please enter a food name", Toast.LENGTH_SHORT).show()
                    kcal == null || kcal <= 0 ->
                        Toast.makeText(this, "Calories must be greater than 0", Toast.LENGTH_SHORT).show()
                    else -> {
                        planMeal(name, kcal)
                        dialog.dismiss()
                    }
                }
            }
        }
        dialog.show()
    }
}