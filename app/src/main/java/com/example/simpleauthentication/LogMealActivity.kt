package com.example.simpleauthentication

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.InputType
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.widget.doAfterTextChanged
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.progressindicator.LinearProgressIndicator
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

class LogMealActivity : AppCompatActivity() {

    private enum class QuantityMode { SERVINGS, GRAMS }

    private val mealTypes = listOf("Breakfast", "Lunch", "Dinner", "Snacks")

    private lateinit var selectedType: String
    private lateinit var selectedDate: String // yyyy-MM-dd

    private lateinit var categoryButtons: Map<String, Button>
    private lateinit var foodAdapter: FoodAdapter
    private lateinit var mealAdapter: MealAdapter

    // Search + live suggestions
    private lateinit var etSearchFood: EditText
    private lateinit var suggestionAdapter: SuggestionAdapter
    private lateinit var rvSuggestions: RecyclerView
    private val handler = Handler(Looper.getMainLooper())
    private var suggestRunnable: Runnable? = null
    private var suggestToken = 0

    // Full online search (button / keyboard search key)
    private lateinit var onlineAdapter: FoodAdapter
    private lateinit var btnSearchOnline: Button
    private lateinit var pbOnlineSearch: LinearProgressIndicator
    private lateinit var tvOnlineStatus: TextView
    private lateinit var rvOnlineFoods: RecyclerView
    private var searchToken = 0
    private var noInternetDialog: AlertDialog? = null
    private var quantitySheet: BottomSheetDialog? = null

    // Blocks a second save while one is still in flight.
    private var isSaving = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_log_meal)

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        selectedType = intent.getStringExtra("mealType")
            ?.takeIf { it in mealTypes } ?: "Breakfast"
        selectedDate = intent.getStringExtra("date")
            ?.takeIf { runCatching { LocalDate.parse(it) }.isSuccess }
            ?: LocalDate.now().toString()

        findViewById<TextView>(R.id.tvLogDate).text =
            "Logging for " + LocalDate.parse(selectedDate)
                .format(DateTimeFormatter.ofPattern("MMMM d, yyyy", Locale.ENGLISH))

        etSearchFood = findViewById(R.id.etSearchFood)

        setupCategories()
        setupFoodList()
        setupSuggestions()
        setupOnlineSearch()
        setupRecentMeals()
        setupCustomFood()
        BottomNav.setup(this, BottomNav.Tab.LOG_MEAL)

        refreshRecent()
    }

    override fun onDestroy() {
        suggestRunnable?.let { handler.removeCallbacks(it) }
        quantitySheet?.dismiss()
        noInternetDialog?.dismiss()
        super.onDestroy()
    }

    // ---------- Categories ----------

    private fun setupCategories() {
        categoryButtons = mapOf(
            "Breakfast" to findViewById(R.id.btnBreakfast),
            "Lunch" to findViewById(R.id.btnLunch),
            "Dinner" to findViewById(R.id.btnDinner),
            "Snacks" to findViewById(R.id.btnSnacks)
        )

        categoryButtons.forEach { (type, button) ->
            button.setOnClickListener {
                selectedType = type
                highlightCategory()
            }
        }
        highlightCategory()
    }

    private fun highlightCategory() {
        categoryButtons.forEach { (type, button) ->
            if (type == selectedType) {
                button.backgroundTintList = ColorStateList.valueOf(Color.parseColor("#4F7942"))
                button.setTextColor(Color.parseColor("#FFFFFF"))
            } else {
                button.backgroundTintList = ColorStateList.valueOf(Color.parseColor("#D8F0CE"))
                button.setTextColor(Color.parseColor("#315B2B"))
            }
        }
    }

    // ---------- Popular foods (local, per serving) ----------

    private fun setupFoodList() {
        foodAdapter = FoodAdapter { food -> showQuantitySheet(food, QuantityMode.SERVINGS) }

        val rvFoods = findViewById<RecyclerView>(R.id.rvFoods)
        rvFoods.layoutManager = LinearLayoutManager(this)
        rvFoods.adapter = foodAdapter
        foodAdapter.submit(FoodRepository.search(""))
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

        etSearchFood.doAfterTextChanged { text ->
            val query = text?.toString().orEmpty().trim()

            // Popular Foods list keeps filtering as you type.
            foodAdapter.submit(FoodRepository.search(query))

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

    // ---------- Full online search (USDA) ----------

    private fun setupOnlineSearch() {
        // Online foods are per 100 g, so they are measured in grams.
        onlineAdapter = FoodAdapter { food -> showQuantitySheet(food, QuantityMode.GRAMS) }

        rvOnlineFoods = findViewById(R.id.rvOnlineFoods)
        rvOnlineFoods.layoutManager = LinearLayoutManager(this)
        rvOnlineFoods.adapter = onlineAdapter

        tvOnlineStatus = findViewById(R.id.tvOnlineStatus)
        pbOnlineSearch = findViewById(R.id.pbOnlineSearch)
        btnSearchOnline = findViewById(R.id.btnSearchOnline)

        btnSearchOnline.setOnClickListener { searchOnline() }

        etSearchFood.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                searchOnline()
                true
            } else {
                false
            }
        }
    }

    private fun searchOnline() {
        if (!btnSearchOnline.isEnabled) return // a search is already running

        val query = etSearchFood.text.toString().trim()
        if (query.length < 2) {
            Toast.makeText(this, "Type at least 2 characters to search online", Toast.LENGTH_SHORT).show()
            return
        }

        if (!NetworkUtils.isOnline(this)) {
            showNoInternetDialog("Turn on Wi-Fi or mobile data to search online foods.")
            return
        }

        hideSuggestions()
        hideKeyboard()
        val token = ++searchToken
        setSearching(true)
        rvOnlineFoods.visibility = View.GONE
        showOnlineStatus("Searching USDA database for \"$query\"...")

        FoodApiRepository.search(
            query = query,
            onResult = { items ->
                if (isCurrentSearch(token)) {
                    setSearching(false)
                    if (items.isEmpty()) {
                        showOnlineStatus("No online results for \"$query\". Try another word.")
                    } else {
                        onlineAdapter.submit(items)
                        rvOnlineFoods.visibility = View.VISIBLE
                        showOnlineStatus("Online results for \"$query\" (calories per 100 g)")
                    }
                }
            },
            onError = { e ->
                if (isCurrentSearch(token)) {
                    setSearching(false)
                    if (e is UnknownHostException || e is ConnectException || e is SocketTimeoutException) {
                        showOnlineStatus("Couldn't reach the food database.")
                        showNoInternetDialog(
                            "We couldn't reach the food database. " +
                                    "Check that Wi-Fi or mobile data is on, then try again."
                        )
                    } else {
                        showOnlineStatus("Online search failed: ${e.message ?: "unknown error"}")
                    }
                }
            }
        )
    }

    private fun setSearching(searching: Boolean) {
        btnSearchOnline.isEnabled = !searching
        btnSearchOnline.text = if (searching) "Searching..." else "Search online (USDA)"
        pbOnlineSearch.visibility = if (searching) View.VISIBLE else View.GONE
    }

    private fun isCurrentSearch(token: Int): Boolean =
        !isFinishing && !isDestroyed && token == searchToken

    private fun showOnlineStatus(message: String) {
        tvOnlineStatus.text = message
        tvOnlineStatus.visibility = View.VISIBLE
    }

    private fun hideKeyboard() {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(etSearchFood.windowToken, 0)
    }

    // ---------- No internet dialog ----------

    private fun showNoInternetDialog(message: String) {
        if (isFinishing || isDestroyed) return
        if (noInternetDialog?.isShowing == true) return

        noInternetDialog = AlertDialog.Builder(this)
            .setTitle("No internet connection")
            .setMessage("$message\n\nYour Popular Foods list still works without internet.")
            .setPositiveButton("Open settings") { _, _ -> openConnectivitySettings() }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun openConnectivitySettings() {
        try {
            startActivity(Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY))
        } catch (e: ActivityNotFoundException) {
            try {
                startActivity(Intent(Settings.ACTION_WIRELESS_SETTINGS))
            } catch (e2: ActivityNotFoundException) {
                Toast.makeText(this, "Please turn on Wi-Fi or mobile data", Toast.LENGTH_LONG).show()
            }
        }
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

        tvTitle.text = "Add to $selectedType"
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

            logMeal(name, kcal)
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

    // ---------- Logged on this day (latest 5, newest on top) ----------

    private fun setupRecentMeals() {
        mealAdapter = MealAdapter { meal -> deleteMeal(meal) }

        val rvRecent = findViewById<RecyclerView>(R.id.rvRecentMeals)
        rvRecent.layoutManager = LinearLayoutManager(this)
        rvRecent.adapter = mealAdapter
    }

    private fun refreshRecent() {
        MealRepository.getMealsForDate(
            date = selectedDate,
            // Repository returns oldest first; reverse so the newest (including a
            // food you just logged again) is on top, then keep the latest 5.
            onResult = { meals -> mealAdapter.submit(meals.reversed().take(5)) },
            onError = { e ->
                Toast.makeText(this, "Unable to load meals: ${e.message}", Toast.LENGTH_LONG).show()
            }
        )
    }

    private fun deleteMeal(meal: Meal) {
        MealRepository.deleteMeal(meal.id) { result ->
            result.onSuccess {
                Toast.makeText(this, "Meal deleted", Toast.LENGTH_SHORT).show()
                refreshRecent()
            }.onFailure { e ->
                Toast.makeText(this, "Delete failed: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    // ---------- Logging ----------

    private fun logMeal(name: String, kcal: Int) {
        if (isSaving) return // ignore taps while a save is in flight
        isSaving = true

        val meal = Meal(
            date = selectedDate,
            mealType = selectedType,
            name = name,
            kcal = kcal
        )

        MealRepository.addMeal(meal) { result ->
            isSaving = false
            result.onSuccess {
                Toast.makeText(this, "Added $name to $selectedType", Toast.LENGTH_SHORT).show()
                refreshRecent()
            }.onFailure { e ->
                Toast.makeText(this, "Unable to log meal: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    // ---------- Custom food ----------

    private fun setupCustomFood() {
        findViewById<ImageButton>(R.id.btnAddFood).setOnClickListener {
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
            .setTitle("Add custom food")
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
                        logMeal(name, kcal)
                        dialog.dismiss()
                    }
                }
            }
        }
        dialog.show()
    }
}