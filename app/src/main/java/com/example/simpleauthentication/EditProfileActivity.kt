package com.example.simpleauthentication

import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.widget.AdapterView
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.annotation.ArrayRes
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.widget.doAfterTextChanged
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import java.util.Locale
import kotlin.math.abs

class EditProfileActivity : AppCompatActivity() {

    private enum class Tone { INFO, WARNING, ERROR }

    // Same order as the first four items of @array/speed_options; the fifth item is "Custom pace".
    private val speedValues = doubleArrayOf(0.25, 0.5, 0.75, 1.0)
    private val customIndex = speedValues.size

    private lateinit var etName: EditText
    private lateinit var etAge: EditText
    private lateinit var spGender: Spinner
    private lateinit var etWeight: EditText
    private lateinit var etHeight: EditText
    private lateinit var spGoal: Spinner
    private lateinit var llPace: View
    private lateinit var spSpeed: Spinner
    private lateinit var etCustomPace: EditText
    private lateinit var tvPaceInfo: TextView
    private lateinit var btnSafePace: Button
    private lateinit var spActivity: Spinner
    private lateinit var btnSave: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_edit_profile)

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        etName = findViewById(R.id.etEditName)
        etAge = findViewById(R.id.etEditAge)
        spGender = findViewById(R.id.spEditGender)
        etWeight = findViewById(R.id.etEditWeight)
        etHeight = findViewById(R.id.etEditHeight)
        spGoal = findViewById(R.id.spEditGoal)
        llPace = findViewById(R.id.llEditPace)
        spSpeed = findViewById(R.id.spEditSpeed)
        etCustomPace = findViewById(R.id.etEditCustomPace)
        tvPaceInfo = findViewById(R.id.tvEditPaceInfo)
        btnSafePace = findViewById(R.id.btnEditSafePace)
        spActivity = findViewById(R.id.spEditActivity)
        btnSave = findViewById(R.id.btnSaveProfile)

        findViewById<ImageButton>(R.id.btnEditBack).setOnClickListener { finish() }

        // Anything that changes the maintenance calories or the pace refreshes the live message.
        etAge.doAfterTextChanged { refreshPace() }
        etWeight.doAfterTextChanged { refreshPace() }
        etHeight.doAfterTextChanged { refreshPace() }
        etCustomPace.doAfterTextChanged { refreshPace() }
        spGender.onPick { refreshPace() }
        spGoal.onPick { refreshPace() }
        spSpeed.onPick { refreshPace() }
        spActivity.onPick { refreshPace() }

        btnSafePace.setOnClickListener {
            val maintenance = currentMaintenance() ?: return@setOnClickListener
            val safe = CalorieCalculator.maxSafeLossPace(spGender.selectedItem.toString(), maintenance)
            spSpeed.setSelection(customIndex)
            etCustomPace.setText(formatNumber(safe))
            refreshPace()
        }

        // Disabled until the saved profile has loaded, so a blank form can never be saved.
        btnSave.isEnabled = false
        btnSave.setOnClickListener { saveProfile() }

        loadProfile()
    }

    private fun Spinner.onPick(action: () -> Unit) {
        onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) =
                action()

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }
    }

    // ---------- Load ----------

    private fun loadProfile() {
        val user = FirebaseAuth.getInstance().currentUser
        if (user == null) {
            Router.route(this)
            return
        }

        FirebaseFirestore.getInstance()
            .collection("users")
            .document(user.uid)
            .get()
            .addOnSuccessListener { doc ->
                prefill(doc)
                btnSave.isEnabled = true
                refreshPace()
            }
            .addOnFailureListener { e ->
                Toast.makeText(this, "Unable to load profile: ${e.message}", Toast.LENGTH_LONG).show()
            }
    }

    private fun prefill(doc: DocumentSnapshot) {
        etName.setText(doc.getString("fullName").orEmpty())

        val weight = (doc.get("weight") as? Number)?.toDouble()
        val goalWeight = (doc.get("goalWeight") as? Number)?.toDouble() // older accounts only

        (doc.get("age") as? Number)?.let { etAge.setText(it.toInt().toString()) }
        weight?.let { etWeight.setText(formatNumber(it)) }
        (doc.get("height") as? Number)?.let { etHeight.setText(formatNumber(it.toDouble())) }

        spGender.setSelection(indexInArray(R.array.gender_options, doc.getString("gender")))
        spActivity.setSelection(indexInArray(R.array.activity_options, doc.getString("activityLevel")))

        val goalType = CalorieCalculator.resolveGoalType(doc.getString("goalType"), weight, goalWeight)
            ?: CalorieCalculator.GOAL_MAINTAIN
        spGoal.setSelection(indexInArray(R.array.goal_options, goalType))

        val savedSpeed = (doc.get("weeklySpeed") as? Number)?.toDouble()
        when {
            savedSpeed == null || savedSpeed <= 0.0 -> spSpeed.setSelection(1) // default 0.5 kg/week
            else -> {
                val presetIndex = speedValues.indexOfFirst { abs(it - savedSpeed) < 0.001 }
                if (presetIndex >= 0) {
                    spSpeed.setSelection(presetIndex)
                } else {
                    spSpeed.setSelection(customIndex)
                    etCustomPace.setText(formatNumber(savedSpeed))
                }
            }
        }
    }

    private fun indexInArray(@ArrayRes arrayId: Int, value: String?): Int =
        resources.getStringArray(arrayId).indexOf(value).coerceAtLeast(0)

    private fun formatNumber(v: Double): String =
        if (v == v.toLong().toDouble()) v.toLong().toString()
        else String.format(Locale.US, "%.2f", v).trimEnd('0').trimEnd('.')

    private fun formatInt(n: Int): String = String.format(Locale.US, "%,d", n)

    // ---------- Pace ----------

    private fun customPaceValue(): Double? =
        etCustomPace.text.toString().trim().replace(',', '.').toDoubleOrNull()
            ?.takeIf { it >= CalorieCalculator.PACE_MIN && it <= CalorieCalculator.PACE_MAX }

    /** The pace chosen in the spinner or custom field; null when the custom value is invalid. */
    private fun selectedPace(): Double? {
        val position = spSpeed.selectedItemPosition
        return if (position in speedValues.indices) speedValues[position] else customPaceValue()
    }

    private fun currentMaintenance(): Double? {
        val age = etAge.text.toString().trim().toIntOrNull() ?: return null
        val weight = etWeight.text.toString().trim().toDoubleOrNull() ?: return null
        val height = etHeight.text.toString().trim().toDoubleOrNull() ?: return null
        if (age <= 0 || weight <= 0 || height <= 0) return null

        val gender = spGender.selectedItem?.toString() ?: return null
        val activity = spActivity.selectedItem?.toString() ?: return null
        return CalorieCalculator.tdee(CalorieCalculator.bmr(gender, weight, height, age), activity)
    }

    private fun refreshPace() {
        val goal = spGoal.selectedItem?.toString()
        val hasPace = goal == CalorieCalculator.GOAL_LOSE || goal == CalorieCalculator.GOAL_GAIN

        llPace.visibility = if (hasPace) View.VISIBLE else View.GONE
        etCustomPace.visibility =
            if (spSpeed.selectedItemPosition == customIndex) View.VISIBLE else View.GONE
        btnSafePace.visibility = View.GONE
        tvPaceInfo.visibility = View.GONE
        if (!hasPace || goal == null) return

        val pace = selectedPace()
        if (pace == null) {
            showPaceMessage(
                "Enter a pace between ${formatNumber(CalorieCalculator.PACE_MIN)} and " +
                        "${formatNumber(CalorieCalculator.PACE_MAX)} kg/week.",
                Tone.ERROR
            )
            return
        }

        val maintenance = currentMaintenance() ?: return
        val gender = spGender.selectedItem.toString()
        val check = CalorieCalculator.checkPace(gender, maintenance, goal, pace)

        when {
            !check.belowFloor ->
                showPaceMessage("This gives you about ${formatInt(check.targetKcal)} kcal/day.", Tone.INFO)

            check.safePace >= CalorieCalculator.PACE_MIN -> {
                showPaceMessage(
                    "At this pace your target would be ${formatInt(check.targetKcal)} kcal, below the " +
                            "${formatInt(check.floorKcal)} kcal minimum. Your fastest safe pace is " +
                            "${formatNumber(check.safePace)} kg/week.",
                    Tone.WARNING
                )
                btnSafePace.text = "Use fastest safe pace (${formatNumber(check.safePace)} kg/week)"
                btnSafePace.visibility = View.VISIBLE
            }

            else -> showPaceMessage(
                "Your maintenance calories are very close to the ${formatInt(check.floorKcal)} kcal " +
                        "minimum, so a safe weight-loss pace isn't available. Your target will be set to the minimum.",
                Tone.WARNING
            )
        }
    }

    private fun showPaceMessage(message: String, tone: Tone) {
        tvPaceInfo.text = message
        when (tone) {
            Tone.INFO -> {
                tvPaceInfo.setBackgroundResource(R.drawable.bg_card_mint)
                tvPaceInfo.setTextColor(ContextCompat.getColor(this, R.color.mealzy_text))
            }
            Tone.WARNING -> {
                tvPaceInfo.setBackgroundColor(Color.parseColor("#FFF3CD"))
                tvPaceInfo.setTextColor(Color.parseColor("#7A5B00"))
            }
            Tone.ERROR -> {
                tvPaceInfo.setBackgroundResource(R.drawable.bg_card_mint)
                tvPaceInfo.setTextColor(ContextCompat.getColor(this, R.color.mealzy_danger))
            }
        }
        tvPaceInfo.visibility = View.VISIBLE
    }

    // ---------- Save ----------

    private fun saveProfile() {
        val name = etName.text.toString().trim()
        val age = etAge.text.toString().trim().toIntOrNull()
        val weight = etWeight.text.toString().trim().toDoubleOrNull()
        val height = etHeight.text.toString().trim().toDoubleOrNull()

        if (name.isEmpty()) {
            Toast.makeText(this, "Please enter your name", Toast.LENGTH_SHORT).show()
            return
        }
        if (age == null || weight == null || height == null) {
            Toast.makeText(this, "Please complete all fields", Toast.LENGTH_SHORT).show()
            return
        }
        if (age < 10 || age > 100) {
            Toast.makeText(this, "Please enter an age between 10 and 100", Toast.LENGTH_SHORT).show()
            return
        }
        if (weight <= 0 || height <= 0) {
            Toast.makeText(this, "Please enter valid measurements", Toast.LENGTH_SHORT).show()
            return
        }

        val goalType = spGoal.selectedItem.toString()
        val speed: Double = if (goalType == CalorieCalculator.GOAL_MAINTAIN) {
            0.0
        } else {
            selectedPace() ?: run {
                Toast.makeText(
                    this,
                    "Enter a pace between ${formatNumber(CalorieCalculator.PACE_MIN)} and " +
                            "${formatNumber(CalorieCalculator.PACE_MAX)} kg/week",
                    Toast.LENGTH_SHORT
                ).show()
                return
            }
        }

        val user = FirebaseAuth.getInstance().currentUser
        if (user == null) {
            Toast.makeText(this, "Please log in again", Toast.LENGTH_SHORT).show()
            return
        }

        val gender = spGender.selectedItem.toString()
        val activityLevel = spActivity.selectedItem.toString()

        // The calculator only needs the direction of the goal, not a real target weight.
        val direction = when (goalType) {
            CalorieCalculator.GOAL_LOSE -> -1.0
            CalorieCalculator.GOAL_GAIN -> 1.0
            else -> 0.0
        }
        val result = CalorieCalculator.dailyGoal(
            gender = gender,
            weightKg = weight,
            heightCm = height,
            age = age,
            activityLevel = activityLevel,
            goalWeightKg = weight + direction,
            weeklySpeed = speed
        )
        val maintenance = CalorieCalculator.tdee(
            CalorieCalculator.bmr(gender, weight, height, age), activityLevel
        )
        // Store the pace the user actually gets, so Profile never contradicts the daily goal.
        val savedSpeed = if (goalType == CalorieCalculator.GOAL_MAINTAIN) 0.0
        else CalorieCalculator.effectivePace(gender, maintenance, result, speed)

        val updates = hashMapOf<String, Any>(
            "fullName" to name,
            "gender" to gender,
            "age" to age,
            "activityLevel" to activityLevel,
            "weight" to weight,
            "height" to height,
            "goalType" to goalType,
            "weeklySpeed" to savedSpeed,
            "dailyCalorieGoal" to result.kcal
        )

        btnSave.isEnabled = false

        // Profile fields and the recalculated goal go out in one write.
        FirebaseFirestore.getInstance()
            .collection("users")
            .document(user.uid)
            .set(updates, SetOptions.merge())
            .addOnSuccessListener {
                val adjusted = if (result.hitFloor) {
                    " (pace adjusted to ${formatNumber(savedSpeed)} kg/week)"
                } else ""
                Toast.makeText(
                    this,
                    "Profile updated. New daily goal: ${formatInt(result.kcal)} kcal$adjusted",
                    Toast.LENGTH_LONG
                ).show()
                finish()
            }
            .addOnFailureListener { e ->
                btnSave.isEnabled = true
                Toast.makeText(this, "Unable to save: ${e.message}", Toast.LENGTH_LONG).show()
            }
    }
}