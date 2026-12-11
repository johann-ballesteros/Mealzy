package com.example.simpleauthentication

import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Bundle
import android.text.InputType
import android.view.View
import android.view.inputmethod.EditorInfo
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
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

class LogMealActivity : AppCompatActivity() {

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
    private lateinit var tvOnlineStatus: TextView
    private lateinit var rvOnlineFoods: RecyclerView
    private var searchToken = 0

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
        foodAdapter = FoodAdapter { food -> logMeal(food.name, food.kcal) }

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
        onlineAdapter = FoodAdapter { food -> logMeal(food.name, food.kcal) }

        rvOnlineFoods = findViewById(R.id.rvOnlineFoods)
        rvOnlineFoods.layoutManager = LinearLayoutManager(this)
        rvOnlineFoods.adapter = onlineAdapter

        tvOnlineStatus = findViewById(R.id.tvOnlineStatus)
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
        val query = etSearchFood.text.toString().trim()
        if (query.length < 2) {
            Toast.makeText(this, "Type at least 2 characters to search online", Toast.LENGTH_SHORT).show()
            return
        }

        val token = ++searchToken
        btnSearchOnline.isEnabled = false
        rvOnlineFoods.visibility = View.GONE
        showOnlineStatus("Searching USDA database...")

        FoodApiRepository.search(
            query = query,
            onResult = { items ->
                if (isCurrentSearch(token)) {
                    btnSearchOnline.isEnabled = true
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
                    btnSearchOnline.isEnabled = true
                    showOnlineStatus("Online search failed: ${e.message ?: "unknown error"}")
                }
            }
        )
    }

    private fun isCurrentSearch(token: Int): Boolean =
        !isFinishing && !isDestroyed && token == searchToken

    private fun showOnlineStatus(message: String) {
        tvOnlineStatus.text = message
        tvOnlineStatus.visibility = View.VISIBLE
    }

    // ---------- Recent meals ----------

    private fun setupRecentMeals() {
        mealAdapter = MealAdapter { meal -> deleteMeal(meal) }

        val rvRecent = findViewById<RecyclerView>(R.id.rvRecentMeals)
        rvRecent.layoutManager = LinearLayoutManager(this)
        rvRecent.adapter = mealAdapter
    }

    private fun refreshRecent() {
        MealRepository.getRecentMeals(
            limit = 20,
            onResult = { meals -> mealAdapter.submit(meals) },
            onError = { e ->
                Toast.makeText(
                    this,
                    "Unable to load recent meals: ${e.message}",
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
        val meal = Meal(
            date = selectedDate,
            mealType = selectedType,
            name = name,
            kcal = kcal
        )

        MealRepository.addMeal(meal) { result ->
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