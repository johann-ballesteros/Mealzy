package com.example.simpleauthentication

import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ProgressBar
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
import com.google.android.material.datepicker.MaterialDatePicker
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt

class MealPlanActivity : AppCompatActivity() {

    private companion object {
        const val KCAL_PER_KG_WEEK = 1100.0 // same constant CalorieCalculator uses
        val QTY_SUFFIX = Regex("""^(.*\S)\s*×\s*(\d+(?:\.\d+)?)$""")
    }

    /** Profile values needed to compute calories. Read from the existing users/{uid} fields. */
    private data class Profile(
        val gender: String,
        val weight: Double,
        val height: Double,
        val age: Int,
        val activity: String,
        val goalWeight: Double,
        val speed: Double
    )

    private val numberFormat = NumberFormat.getIntegerInstance(Locale.US)
    private val fullDateFormatter = DateTimeFormatter.ofPattern("MMMM d, yyyy", Locale.ENGLISH)
    private val shortDateFormatter = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.ENGLISH)
    private val shortDateYearFormatter = DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", Locale.ENGLISH)

    private var selectedDate: LocalDate = LocalDate.now()

    // Calorie plan state
    private val paceValues = doubleArrayOf(0.25, 0.5, 0.75, 1.0) // same order as the chips
    private var profile: Profile? = null
    private var storedGoal: Int? = null
    private var currentGoal: Int = 0
    private var lastMeals: List<Meal> = emptyList()

    private lateinit var tvGreeting: TextView
    private lateinit var tvDayLabel: TextView
    private lateinit var txtCurrentDate: TextView
    private lateinit var txtCalorieGoal: TextView
    private lateinit var txtTotalCalories: TextView      // consumed (number only)
    private lateinit var txtRemainingCalories: TextView  // remaining (number only)
    private lateinit var tvRemainingLabel: TextView
    private lateinit var tvStatus: TextView
    private lateinit var tvMealCount: TextView
    private lateinit var progressCalories: ProgressBar

    private lateinit var tvBreakfastMeal: TextView
    private lateinit var tvBreakfastCalories: TextView
    private lateinit var tvLunchMeal: TextView
    private lateinit var tvLunchCalories: TextView
    private lateinit var tvDinnerMeal: TextView
    private lateinit var tvDinnerCalories: TextView
    private lateinit var tvSnacksMeal: TextView
    private lateinit var tvSnacksCalories: TextView

    // Plan card
    private lateinit var cardPlan: View
    private lateinit var tvMaintenance: TextView
    private lateinit var tvPlanDirection: TextView
    private lateinit var tvPaceLabel: TextView
    private lateinit var llPaceRow: LinearLayout
    private lateinit var tvPaceInfo: TextView
    private lateinit var tvPaceNote: TextView
    private lateinit var paceChips: List<TextView>

    // Logged meals (edit / delete)
    private lateinit var manageAdapter: MealManageAdapter
    private lateinit var tvNoMeals: TextView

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
        setupPaceChips()
        setupManageList()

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
        tvRemainingLabel = findViewById(R.id.tvRemainingLabel)
        tvStatus = findViewById(R.id.tvStatus)
        tvMealCount = findViewById(R.id.tvMealCount)
        progressCalories = findViewById(R.id.progressCalories)

        tvBreakfastMeal = findViewById(R.id.tvBreakfastMeal)
        tvBreakfastCalories = findViewById(R.id.tvBreakfastCalories)
        tvLunchMeal = findViewById(R.id.tvLunchMeal)
        tvLunchCalories = findViewById(R.id.tvLunchCalories)
        tvDinnerMeal = findViewById(R.id.tvDinnerMeal)
        tvDinnerCalories = findViewById(R.id.tvDinnerCalories)
        tvSnacksMeal = findViewById(R.id.tvSnacksMeal)
        tvSnacksCalories = findViewById(R.id.tvSnacksCalories)

        cardPlan = findViewById(R.id.cardPlan)
        tvMaintenance = findViewById(R.id.tvMaintenance)
        tvPlanDirection = findViewById(R.id.tvPlanDirection)
        tvPaceLabel = findViewById(R.id.tvPaceLabel)
        llPaceRow = findViewById(R.id.llPaceRow)
        tvPaceInfo = findViewById(R.id.tvPaceInfo)
        tvPaceNote = findViewById(R.id.tvPaceNote)
        paceChips = listOf(
            findViewById(R.id.chipPace1),
            findViewById(R.id.chipPace2),
            findViewById(R.id.chipPace3),
            findViewById(R.id.chipPace4)
        )

        tvNoMeals = findViewById(R.id.tvNoMeals)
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
                tvGreeting.text = "Hi, $firstName 👋"

                profile = readProfile(userDoc)
                storedGoal = (userDoc.get("dailyCalorieGoal") as? Number)?.toInt()

                // No profile data at all: send the user to set it up instead of guessing a goal.
                if (profile == null && storedGoal == null) {
                    Toast.makeText(this, "Please complete your profile first", Toast.LENGTH_SHORT).show()
                    startActivity(Intent(this, InfosActivity::class.java))
                    return@addOnSuccessListener
                }

                updatePlanCard()

                MealRepository.loadMealsForDate(
                    uid = user.uid,
                    date = requestedDate.toString(),
                    onResult = { meals ->
                        // Ignore stale responses if the user already switched days
                        if (requestedDate == selectedDate) {
                            lastMeals = meals
                            render()
                        }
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

    private fun readProfile(doc: DocumentSnapshot): Profile? {
        val gender = doc.getString("gender") ?: return null
        val activity = doc.getString("activityLevel") ?: return null
        val age = (doc.get("age") as? Number)?.toInt() ?: return null
        val weight = (doc.get("weight") as? Number)?.toDouble() ?: return null
        val height = (doc.get("height") as? Number)?.toDouble() ?: return null
        val goalWeight = (doc.get("goalWeight") as? Number)?.toDouble() ?: return null
        val speed = (doc.get("weeklySpeed") as? Number)?.toDouble() ?: 0.5
        return Profile(gender, weight, height, age, activity, goalWeight, speed)
    }

    // ---------- Calorie plan: maintenance + pace ----------

    private fun setupPaceChips() {
        paceChips.forEachIndexed { index, chip ->
            chip.setOnClickListener { onPaceSelected(index) }
        }
    }

    private fun onPaceSelected(index: Int) {
        val p = profile ?: return
        val newSpeed = paceValues[index]
        if (abs(newSpeed - p.speed) < 0.001) return

        profile = p.copy(speed = newSpeed)
        updatePlanCard()
        render()

        val user = FirebaseAuth.getInstance().currentUser ?: return
        val updates = hashMapOf<String, Any>(
            "weeklySpeed" to newSpeed,
            "dailyCalorieGoal" to currentGoal
        )
        FirebaseFirestore.getInstance()
            .collection("users")
            .document(user.uid)
            .set(updates, SetOptions.merge())
            .addOnFailureListener { e ->
                Toast.makeText(this, "Couldn't save your pace: ${e.message}", Toast.LENGTH_LONG).show()
            }
    }

    /** Recomputes maintenance + target from the profile and refreshes the plan card. */
    private fun updatePlanCard() {
        val p = profile
        if (p == null) {
            // Older document without full profile data: use the saved goal only.
            cardPlan.visibility = View.GONE
            currentGoal = storedGoal ?: 0
            return
        }

        cardPlan.visibility = View.VISIBLE

        val bmr = CalorieCalculator.bmr(p.gender, p.weight, p.height, p.age)
        val maintenance = CalorieCalculator.tdee(bmr, p.activity)
        val result = CalorieCalculator.dailyGoal(
            p.gender, p.weight, p.height, p.age, p.activity, p.goalWeight, p.speed
        )
        currentGoal = result.kcal

        tvMaintenance.text = "${fmt(maintenance.roundToInt())} kcal"

        val sameWeight = p.goalWeight == p.weight
        val diff = abs(p.weight - p.goalWeight)
        tvPlanDirection.text = when {
            sameWeight -> "Goal: maintain ${fmtKg(p.weight)} kg"
            p.goalWeight < p.weight -> "Goal: lose ${fmtKg(diff)} kg"
            else -> "Goal: gain ${fmtKg(diff)} kg"
        }

        tvPaceLabel.visibility = if (sameWeight) View.GONE else View.VISIBLE
        llPaceRow.visibility = if (sameWeight) View.GONE else View.VISIBLE

        // Highlight the selected pace
        paceChips.forEachIndexed { i, chip ->
            val selected = abs(paceValues[i] - p.speed) < 0.001
            chip.backgroundTintList = ColorStateList.valueOf(
                Color.parseColor(if (selected) "#4F7942" else "#D8F0CE")
            )
            chip.setTextColor(Color.parseColor(if (selected) "#FFFFFF" else "#4F7942"))
        }

        // If the safety floor kicked in, the real pace is slower than the chosen one.
        val effectiveSpeed = if (result.hitFloor) {
            ((maintenance - result.kcal) / KCAL_PER_KG_WEEK).coerceAtLeast(0.0)
        } else {
            p.speed
        }

        tvPaceInfo.text = when {
            sameWeight -> "Your calories are set to maintain your current weight."
            effectiveSpeed > 0 -> {
                val weeks = ceil(diff / effectiveSpeed).toInt()
                val time = if (weeks == 1) "about 1 week" else "about $weeks weeks"
                "Target ${fmt(result.kcal)} kcal/day · $time to reach ${fmtKg(p.goalWeight)} kg"
            }
            else -> "Target ${fmt(result.kcal)} kcal/day. Try a slower pace for progress."
        }

        tvPaceNote.visibility = if (result.hitFloor) View.VISIBLE else View.GONE
    }

    // ---------- Rendering meals ----------

    private fun render() {
        val goal = currentGoal
        val meals = lastMeals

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

        val consumed = meals.sumOf { it.kcal }
        val remaining = goal - consumed

        txtCalorieGoal.text = "${fmt(goal)} kcal"
        txtTotalCalories.text = fmt(consumed)
        txtRemainingCalories.text = fmt(abs(remaining))
        tvRemainingLabel.text = if (remaining >= 0) "kcal left" else "kcal over"

        progressCalories.max = goal.coerceAtLeast(1)
        progressCalories.progress = minOf(consumed, goal).coerceAtLeast(0)

        tvStatus.text = when {
            meals.isEmpty() -> "Nothing logged yet"
            remaining < 0 -> "You're over your goal by ${fmt(-remaining)} kcal"
            else -> "${(consumed * 100f / goal.coerceAtLeast(1)).roundToInt()}% of your daily goal"
        }
        tvMealCount.text = if (meals.size == 1) "1 item logged" else "${meals.size} items logged"

        manageAdapter.submit(meals)
        tvNoMeals.visibility = if (meals.isEmpty()) View.VISIBLE else View.GONE
    }

    // ---------- Edit / delete logged meals ----------

    private fun setupManageList() {
        manageAdapter = MealManageAdapter(
            onEdit = { meal -> showEditDialog(meal) },
            onDelete = { meal -> confirmDelete(meal) }
        )
        val rv = findViewById<RecyclerView>(R.id.rvDayMeals)
        rv.layoutManager = LinearLayoutManager(this)
        rv.adapter = manageAdapter
    }

    private fun confirmDelete(meal: Meal) {
        AlertDialog.Builder(this)
            .setTitle("Delete meal?")
            .setMessage("Remove \"${meal.name}\" (${fmt(meal.kcal)} kcal) from ${meal.mealType}?")
            .setPositiveButton("Delete") { _, _ ->
                MealRepository.deleteMeal(meal.id) { result ->
                    result.onSuccess {
                        Toast.makeText(this, "Meal deleted", Toast.LENGTH_SHORT).show()
                        refresh()
                    }.onFailure { e ->
                        Toast.makeText(this, "Delete failed: ${e.message}", Toast.LENGTH_LONG).show()
                    }
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    /**
     * Edits the quantity. The name may end in " × N" (this is how LogMealActivity names
     * multiples), so kcal per single unit = kcal / N, and the new total = per unit × new quantity.
     */
    private fun showEditDialog(meal: Meal) {
        val match = QTY_SUFFIX.find(meal.name)
        val baseName = match?.groupValues?.get(1)?.trim() ?: meal.name
        val currentQty = match?.groupValues?.get(2)?.toDoubleOrNull()?.takeIf { it > 0 } ?: 1.0
        val perUnit = meal.kcal / currentQty

        val view = layoutInflater.inflate(R.layout.dialog_edit_meal, null)
        val tvName = view.findViewById<TextView>(R.id.tvEditMealName)
        val tvBase = view.findViewById<TextView>(R.id.tvEditMealBase)
        val etQty = view.findViewById<EditText>(R.id.etEditQty)
        val tvPreview = view.findViewById<TextView>(R.id.tvEditPreview)

        tvName.text = baseName
        tvBase.text = "${fmt(perUnit.roundToInt())} kcal each · ${meal.mealType}"
        etQty.setText(formatQty(currentQty))
        etQty.setSelection(etQty.text.length)

        fun parseQty(): Double? =
            etQty.text.toString().trim().replace(',', '.').toDoubleOrNull()
                ?.takeIf { it in 0.25..99.0 }

        fun refreshPreview() {
            val qty = parseQty()
            tvPreview.text =
                if (qty == null) "Enter 0.25 to 99"
                else "= ${fmt((perUnit * qty).roundToInt())} kcal"
        }
        etQty.doAfterTextChanged { refreshPreview() }
        refreshPreview()

        val dialog = AlertDialog.Builder(this)
            .setTitle("Edit quantity")
            .setView(view)
            .setPositiveButton("Save", null) // overridden below so invalid input keeps it open
            .setNegativeButton("Cancel", null)
            .create()

        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val qty = parseQty()
                if (qty == null) {
                    Toast.makeText(this, "Quantity must be between 0.25 and 99", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                val newKcal = (perUnit * qty).roundToInt()
                if (newKcal <= 0) {
                    Toast.makeText(this, "Calories must be greater than 0", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                val newName = if (qty == 1.0) baseName else "$baseName × ${formatQty(qty)}"

                MealRepository.updateMeal(meal.id, newName, newKcal) { result ->
                    result.onSuccess {
                        Toast.makeText(this, "Meal updated", Toast.LENGTH_SHORT).show()
                        refresh()
                    }.onFailure { e ->
                        Toast.makeText(this, "Update failed: ${e.message}", Toast.LENGTH_LONG).show()
                    }
                }
                dialog.dismiss()
            }
        }
        dialog.show()
    }

    // ---------- Formatting ----------

    private fun fmt(value: Int): String = numberFormat.format(value)

    /** 75.0 -> "75", 72.5 -> "72.5" */
    private fun fmtKg(v: Double): String =
        if (v == v.toLong().toDouble()) v.toLong().toString() else String.format(Locale.US, "%.1f", v)

    /** 1.0 -> "1", 1.5 -> "1.5", 0.25 -> "0.25" */
    private fun formatQty(value: Double): String =
        String.format(Locale.US, "%.2f", value).trimEnd('0').trimEnd('.')
}