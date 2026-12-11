package com.example.simpleauthentication

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.InputType
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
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

    private class TypeTile(
        val circle: TextView,
        val label: TextView,
        val tintRes: Int,
        val accentRes: Int
    )

    private val mealTypes = listOf("Breakfast", "Lunch", "Dinner", "Snacks")

    private lateinit var selectedType: String
    private lateinit var selectedDate: String // yyyy-MM-dd

    private lateinit var typeTiles: Map<String, TypeTile>
    private lateinit var foodAdapter: FoodAdapter
    private lateinit var mealAdapter: MealAdapter

    // Search + live suggestions
    private lateinit var etSearchFood: EditText
    private lateinit var suggestionAdapter: SuggestionAdapter
    private lateinit var rvSuggestions: RecyclerView
    private lateinit var tvRecentEmpty: TextView
    private lateinit var pbOnlineSearch: LinearProgressIndicator
    private lateinit var tvOnlineStatus: TextView
    private val handler = Handler(Looper.getMainLooper())
    private var suggestRunnable: Runnable? = null
    private var suggestToken = 0

    // True while an Enter / search-key search is running (it owns the bar and status).
    private var fullSearching = false
    private var noInternetDialog: AlertDialog? = null

    private var quantitySheet: BottomSheetDialog? = null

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
        selectedDate = intent.getStringExtra("date")
            ?.takeIf { runCatching { LocalDate.parse(it) }.isSuccess }
            ?: LocalDate.now().toString()

        findViewById<TextView>(R.id.tvLogDate).text =
            "Logging for " + LocalDate.parse(selectedDate)
                .format(DateTimeFormatter.ofPattern("MMMM d, yyyy", Locale.ENGLISH))

        etSearchFood = findViewById(R.id.etSearchFood)
        tvRecentEmpty = findViewById(R.id.tvRecentEmpty)
        pbOnlineSearch = findViewById(R.id.pbOnlineSearch)
        tvOnlineStatus = findViewById(R.id.tvOnlineStatus)

        setupCategories()
        setupFoodList()
        setupSuggestions()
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

    /** Selected type gets its saturated accent colour, bold label and a slightly bigger circle. */
    private fun highlightCategory() {
        typeTiles.forEach { (type, tile) ->
            val selected = type == selectedType
            val fill = ContextCompat.getColor(this, if (selected) tile.accentRes else tile.tintRes)
            tile.circle.backgroundTintList = ColorStateList.valueOf(fill)
            tile.circle.scaleX = if (selected) 1.1f else 1f
            tile.circle.scaleY = if (selected) 1.1f else 1f
            tile.label.setTextColor(
                ContextCompat.getColor(this, if (selected) R.color.mealzy_text else R.color.mealzy_muted)
            )
            tile.label.setTypeface(null, if (selected) Typeface.BOLD else Typeface.NORMAL)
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

    // ---------- Live suggestions (typing) and full search (Enter) ----------

    private fun setupSuggestions() {
        suggestionAdapter = SuggestionAdapter { s ->
            hideSuggestions()
            hideStatus()
            hideKeyboard()
            showQuantitySheet(
                s.food,
                if (s.online) QuantityMode.GRAMS else QuantityMode.SERVINGS
            )
        }

        rvSuggestions = findViewById(R.id.rvSuggestions)
        rvSuggestions.layoutManager = LinearLayoutManager(this)
        rvSuggestions.adapter = suggestionAdapter

        // Enter on the on-screen keyboard (search / done / go) or a hardware keyboard.
        etSearchFood.setOnEditorActionListener { _, actionId, event ->
            val isEnterKey = event != null &&
                    event.keyCode == KeyEvent.KEYCODE_ENTER &&
                    event.action == KeyEvent.ACTION_DOWN
            val isImeAction = actionId == EditorInfo.IME_ACTION_SEARCH ||
                    actionId == EditorInfo.IME_ACTION_DONE ||
                    actionId == EditorInfo.IME_ACTION_GO

            if (isImeAction || isEnterKey) {
                searchOnline()
                true
            } else {
                false
            }
        }

        etSearchFood.doAfterTextChanged { text ->
            val query = text?.toString().orEmpty().trim()

            // Popular Foods list keeps filtering as you type.
            foodAdapter.submit(FoodRepository.search(query))

            // Typing cancels any pending lookup and any running full search.
            suggestRunnable?.let { handler.removeCallbacks(it) }
            val token = ++suggestToken
            fullSearching = false

            if (query.length < 2) {
                hideSuggestions()
                hideStatus()
                return@doAfterTextChanged
            }

            val local = FoodRepository.search(query).take(4).map { Suggestion(it, false) }
            showSuggestions(local)

            // Offline: say so inline (no popup while typing).
            if (!NetworkUtils.isOnline(this)) {
                pbOnlineSearch.visibility = View.GONE
                showStatus("You're offline. Showing local foods only.")
                return@doAfterTextChanged
            }

            // Online: show activity right away, fetch after a short pause.
            pbOnlineSearch.visibility = View.VISIBLE
            showStatus("Searching online for \"$query\"…")

            val run = Runnable {
                FoodApiRepository.search(
                    query = query,
                    pageSize = 6,
                    onResult = { items ->
                        if (token == suggestToken && !isFinishing && !isDestroyed) {
                            showSuggestions(local + items.take(5).map { Suggestion(it, true) })
                            pbOnlineSearch.visibility = View.GONE
                            showStatus(
                                if (items.isEmpty()) "No online suggestions for \"$query\"."
                                else "Online suggestions added. Press Enter for the full list."
                            )
                        }
                    },
                    onError = { e ->
                        if (token == suggestToken && !isFinishing && !isDestroyed) {
                            pbOnlineSearch.visibility = View.GONE
                            showStatus("Online suggestions unavailable: ${e.message ?: "unknown error"}")
                        }
                    }
                )
            }
            suggestRunnable = run
            handler.postDelayed(run, 350)
        }
    }

    /** Full USDA search (15 results) with loading bar and the no-internet dialog. */
    private fun searchOnline() {
        if (fullSearching) return // already running

        val query = etSearchFood.text.toString().trim()
        if (query.length < 2) {
            Toast.makeText(this, "Type at least 2 characters to search online", Toast.LENGTH_SHORT).show()
            return
        }

        hideSuggestions() // cancels pending typing lookups and bumps the token
        hideKeyboard()

        val local = FoodRepository.search(query).take(4).map { Suggestion(it, false) }
        showSuggestions(local)

        if (!NetworkUtils.isOnline(this)) {
            pbOnlineSearch.visibility = View.GONE
            showStatus("You're offline. Showing local foods only.")
            showNoInternetDialog("Turn on Wi-Fi or mobile data to search online foods.")
            return
        }

        val token = suggestToken
        fullSearching = true
        pbOnlineSearch.visibility = View.VISIBLE
        showStatus("Searching USDA database for \"$query\"…")

        FoodApiRepository.search(
            query = query,
            pageSize = 15,
            onResult = { items ->
                if (token == suggestToken && !isFinishing && !isDestroyed) {
                    fullSearching = false
                    pbOnlineSearch.visibility = View.GONE
                    showSuggestions(local + items.map { Suggestion(it, true) })
                    showStatus(
                        if (items.isEmpty()) "No online results for \"$query\". Try another word."
                        else "Online results for \"$query\" (calories per 100 g)"
                    )
                }
            },
            onError = { e ->
                if (token == suggestToken && !isFinishing && !isDestroyed) {
                    fullSearching = false
                    pbOnlineSearch.visibility = View.GONE
                    if (e is UnknownHostException || e is ConnectException || e is SocketTimeoutException) {
                        showStatus("Couldn't reach the food database.")
                        showNoInternetDialog(
                            "We couldn't reach the food database. " +
                                    "Check that Wi-Fi or mobile data is on, then try again."
                        )
                    } else {
                        showStatus("Online search failed: ${e.message ?: "unknown error"}")
                    }
                }
            }
        )
    }

    private fun showSuggestions(list: List<Suggestion>) {
        suggestionAdapter.submit(list)
        rvSuggestions.visibility = if (list.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun hideSuggestions() {
        suggestRunnable?.let { handler.removeCallbacks(it) }
        suggestToken++
        fullSearching = false
        rvSuggestions.visibility = View.GONE
    }

    private fun showStatus(message: String) {
        tvOnlineStatus.text = message
        tvOnlineStatus.visibility = View.VISIBLE
    }

    private fun hideStatus() {
        pbOnlineSearch.visibility = View.GONE
        tvOnlineStatus.visibility = View.GONE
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

    // ---------- Logged on this day (recent 5, newest on top) ----------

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
            onResult = { meals ->
                val recent = meals.reversed().take(5)
                mealAdapter.submit(recent)
                tvRecentEmpty.visibility = if (recent.isEmpty()) View.VISIBLE else View.GONE
            },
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
                        logMeal(name, kcal)
                        dialog.dismiss()
                    }
                }
            }
        }
        dialog.show()
    }
}