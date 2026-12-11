package com.example.simpleauthentication

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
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

    // Online search
    private lateinit var onlineAdapter: FoodAdapter
    private lateinit var etSearchFood: EditText
    private lateinit var btnSearchOnline: Button
    private lateinit var pbOnlineSearch: LinearProgressIndicator
    private lateinit var tvOnlineStatus: TextView
    private lateinit var rvOnlineFoods: RecyclerView
    private var searchToken = 0
    private var noInternetDialog: AlertDialog? = null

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

        // Extras with defaults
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
        setupOnlineSearch()
        setupRecentMeals()
        setupCustomFood()
        setupBottomNav()

        refreshRecent()
    }

    override fun onDestroy() {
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

    // ---------- Food list + search ----------

    private fun setupFoodList() {
        // Local foods are measured in servings.
        foodAdapter = FoodAdapter { food -> showQuantityDialog(food, QuantityMode.SERVINGS) }

        val rvFoods = findViewById<RecyclerView>(R.id.rvFoods)
        rvFoods.layoutManager = LinearLayoutManager(this)
        rvFoods.adapter = foodAdapter
        foodAdapter.submit(FoodRepository.search(""))

        etSearchFood.doAfterTextChanged { text ->
            foodAdapter.submit(FoodRepository.search(text?.toString().orEmpty()))
        }
    }

    // ---------- Online search (USDA) ----------

    private fun setupOnlineSearch() {
        // Online foods are per 100 g, so they are measured in grams.
        onlineAdapter = FoodAdapter { food -> showQuantityDialog(food, QuantityMode.GRAMS) }

        rvOnlineFoods = findViewById(R.id.rvOnlineFoods)
        rvOnlineFoods.layoutManager = LinearLayoutManager(this)
        rvOnlineFoods.adapter = onlineAdapter

        tvOnlineStatus = findViewById(R.id.tvOnlineStatus)
        pbOnlineSearch = findViewById(R.id.pbOnlineSearch)
        btnSearchOnline = findViewById(R.id.btnSearchOnline)

        btnSearchOnline.setOnClickListener { searchOnline() }

        // Keyboard "search" key does the same thing as the button.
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

        // Fail fast instead of waiting for a network timeout.
        if (!NetworkUtils.isOnline(this)) {
            showNoInternetDialog("Turn on Wi-Fi or mobile data to search online foods.")
            return
        }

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
            // Quick panel with the Wi-Fi and mobile data toggles.
            startActivity(Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY))
        } catch (e: ActivityNotFoundException) {
            try {
                startActivity(Intent(Settings.ACTION_WIRELESS_SETTINGS))
            } catch (e2: ActivityNotFoundException) {
                Toast.makeText(this, "Please turn on Wi-Fi or mobile data", Toast.LENGTH_LONG).show()
            }
        }
    }

    // ---------- Quantity dialog (servings / grams) ----------

    private fun showQuantityDialog(food: FoodItem, mode: QuantityMode) {
        val grams = mode == QuantityMode.GRAMS
        val minQty = if (grams) 1.0 else 0.25
        val maxQty = if (grams) 5000.0 else 20.0

        val displayName = if (grams) food.name.removeSuffix(" (100 g)") else food.name

        val layout = LinearLayout(this)
        layout.orientation = LinearLayout.VERTICAL
        layout.setPadding(50, 20, 50, 0)

        val tvFood = TextView(this)
        tvFood.text = displayName
        tvFood.textSize = 16f
        tvFood.setTextColor(Color.parseColor("#222222"))

        val etQty = EditText(this)
        etQty.hint = if (grams) "Amount in grams" else "Number of servings"
        etQty.inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
        etQty.setSingleLine()
        etQty.setText(if (grams) "100" else "1")

        val tvPreview = TextView(this)
        tvPreview.textSize = 14f
        tvPreview.setTextColor(Color.parseColor("#4F7942"))
        tvPreview.setPadding(0, 16, 0, 0)

        layout.addView(tvFood)
        layout.addView(etQty)
        layout.addView(tvPreview)

        fun parseQty(): Double? =
            etQty.text.toString().trim().replace(',', '.').toDoubleOrNull()

        fun kcalFor(qty: Double): Int =
            if (grams) (food.kcal * qty / 100.0).roundToInt()
            else (food.kcal * qty).roundToInt()

        fun nameFor(qty: Double): String =
            if (grams) "$displayName (${formatQty(qty)} g)"
            else if (qty == 1.0) food.name
            else "${food.name} × ${formatQty(qty)}"

        fun updatePreview() {
            val qty = parseQty()
            tvPreview.text = if (qty == null || qty < minQty || qty > maxQty) {
                "Enter ${formatQty(minQty)} to ${formatQty(maxQty)}" + if (grams) " g" else " servings"
            } else {
                "= ${kcalFor(qty)} kcal"
            }
        }
        etQty.doAfterTextChanged { updatePreview() }
        updatePreview()

        val dialog = AlertDialog.Builder(this)
            .setTitle("Add to $selectedType")
            .setView(layout)
            .setPositiveButton("Add", null) // overridden below so invalid input keeps it open
            .setNegativeButton("Cancel", null)
            .create()

        dialog.setOnShowListener {
            dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE)
            etQty.requestFocus()
            etQty.selectAll()

            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val qty = parseQty()
                val kcal = qty?.let { kcalFor(it) } ?: 0

                when {
                    qty == null || qty < minQty || qty > maxQty ->
                        Toast.makeText(
                            this,
                            "Enter a value from ${formatQty(minQty)} to ${formatQty(maxQty)}",
                            Toast.LENGTH_SHORT
                        ).show()
                    kcal <= 0 ->
                        Toast.makeText(this, "Calories must be greater than 0", Toast.LENGTH_SHORT).show()
                    else -> {
                        logMeal(nameFor(qty), kcal)
                        dialog.dismiss()
                    }
                }
            }
        }
        dialog.show()
    }

    /** 1.0 -> "1", 1.5 -> "1.5", 0.25 -> "0.25" */
    private fun formatQty(value: Double): String =
        String.format(Locale.US, "%.2f", value).trimEnd('0').trimEnd('.')

    // ---------- Meals logged for this day ----------

    private fun setupRecentMeals() {
        mealAdapter = MealAdapter { meal -> deleteMeal(meal) }

        val rvRecent = findViewById<RecyclerView>(R.id.rvRecentMeals)
        rvRecent.layoutManager = LinearLayoutManager(this)
        rvRecent.adapter = mealAdapter
    }

    private fun refreshRecent() {
        MealRepository.getMealsForDate(
            date = selectedDate,
            onResult = { meals -> mealAdapter.submit(meals.reversed()) }, // newest first
            onError = { e ->
                Toast.makeText(
                    this,
                    "Unable to load meals: ${e.message}",
                    Toast.LENGTH_LONG
                ).show()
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
        findViewById<android.widget.ImageButton>(R.id.btnAddFood).setOnClickListener {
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

    // ---------- Bottom nav ----------
    private fun setupBottomNav() {
        BottomNav.setup(this, BottomNav.Tab.LOG_MEAL)
    }
}