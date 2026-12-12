package com.example.simpleauthentication

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.util.TypedValue
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.NumberPicker
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.widget.doAfterTextChanged
import com.google.android.material.progressindicator.LinearProgressIndicator
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

class InfosActivity : AppCompatActivity() {

    private companion object {
        const val TOTAL_STEPS = 6
        const val STEP_GENDER = 0
        const val STEP_ACTIVITY = 3
        const val STEP_GOAL = 4
        const val STEP_SUMMARY = 5

        // Also the values saved to Firestore as goalType
        const val GOAL_LOSE = CalorieCalculator.GOAL_LOSE
        const val GOAL_MAINTAIN = CalorieCalculator.GOAL_MAINTAIN
        const val GOAL_GAIN = CalorieCalculator.GOAL_GAIN

        const val AGE_MIN = 10
        const val AGE_MAX = 100
        const val HEIGHT_MIN = 100
        const val HEIGHT_MAX = 250
        const val WEIGHT_MIN = 30.0
        const val WEIGHT_MAX = 250.0
        const val WEIGHT_STEP = 0.5
    }

    private enum class Tone { INFO, WARNING, ERROR }

    private data class Plan(
        val gender: String,
        val age: Int,
        val height: Double,
        val weight: Double,
        val goalType: String,
        val speed: Double,           // pace the user selected
        val effectiveSpeed: Double,  // pace actually achieved (differs when the floor applied)
        val activity: String,
        val maintenance: Double,
        val result: DailyGoalResult
    )

    // Title, emoji icon, description
    private val activityOptions = listOf(
        Triple("Sedentary", "🛋️", "Little or no exercise (0–1 days/week)"),
        Triple("Lightly Active", "🚶", "Light exercise (1–2 days/week)"),
        Triple("Moderately Active", "🚴", "Moderate exercise (3–5 days/week)"),
        Triple("Active", "🏃", "Hard exercise (6–7 days/week)"),
        Triple("Very Active", "🏆", "Very intense exercise or physical job")
    )
    private val paceValues = listOf(0.25, 0.5, 0.75, 1.0)

    private val weightLabels: Array<String> = Array(
        ((WEIGHT_MAX - WEIGHT_MIN) / WEIGHT_STEP).roundToInt() + 1
    ) { i -> String.format(Locale.US, "%.1f", WEIGHT_MIN + i * WEIGHT_STEP) }

    // Answers that need a tap (the pickers are read directly when needed)
    private var gender: String? = null
    private var activityLevel: String? = null
    private var goalType: String? = null
    private var pace: Double = 0.5
    private var paceIsCustom = false

    // Set while the chosen pace is under the calorie floor; the Next button then offers this pace.
    private var safePaceOffer: Double? = null

    private var step = STEP_GENDER

    private lateinit var pages: List<View>
    private lateinit var backCallback: OnBackPressedCallback

    private lateinit var btnBack: ImageButton
    private lateinit var btnNext: Button
    private lateinit var tvGoBack: TextView
    private lateinit var tvStep: TextView
    private lateinit var pbProgress: LinearProgressIndicator

    private lateinit var cardMale: View
    private lateinit var cardFemale: View
    private lateinit var tvMaleCheck: View
    private lateinit var tvFemaleCheck: View

    private lateinit var npAge: NumberPicker
    private lateinit var npHeight: NumberPicker
    private lateinit var npWeight: NumberPicker

    private lateinit var activityRows: List<View>
    private lateinit var paceRows: List<View>

    private lateinit var cardLose: View
    private lateinit var cardMaintain: View
    private lateinit var cardGain: View
    private lateinit var llPaceSection: View
    private lateinit var tvMaintainHint: View
    private lateinit var llCustomPace: View
    private lateinit var etCustomPace: EditText
    private lateinit var tvPaceFeedback: TextView

    private lateinit var tvSumGoal: TextView
    private lateinit var tvSumWeight: TextView
    private lateinit var tvSumTarget: TextView
    private lateinit var tvSumMaintenance: TextView
    private lateinit var tvSumPace: TextView
    private lateinit var llSumPaceRow: View
    private lateinit var tvSumNote: View

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_infos)

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        bindViews()
        setupGender()
        setupPickers()
        setupActivityOptions()
        setupGoal()

        backCallback = object : OnBackPressedCallback(false) {
            override fun handleOnBackPressed() = goBack()
        }
        onBackPressedDispatcher.addCallback(this, backCallback)

        btnBack.setOnClickListener { goBack() }
        tvGoBack.setOnClickListener { goBack() }
        btnNext.setOnClickListener { onNext() }

        pbProgress.max = TOTAL_STEPS
        showStep(STEP_GENDER)
    }

    private fun bindViews() {
        pages = listOf(
            findViewById(R.id.pageGender),
            findViewById(R.id.pageAge),
            findViewById(R.id.pageMeasure),
            findViewById(R.id.pageActivity),
            findViewById(R.id.pageGoal),
            findViewById(R.id.pageSummary)
        )

        btnBack = findViewById(R.id.btnInfosBack)
        btnNext = findViewById(R.id.btnInfosNext)
        tvGoBack = findViewById(R.id.tvInfosGoBack)
        tvStep = findViewById(R.id.tvInfosStep)
        pbProgress = findViewById(R.id.pbInfosProgress)

        cardMale = findViewById(R.id.cardMale)
        cardFemale = findViewById(R.id.cardFemale)
        tvMaleCheck = findViewById(R.id.tvMaleCheck)
        tvFemaleCheck = findViewById(R.id.tvFemaleCheck)

        npAge = findViewById(R.id.npAge)
        npHeight = findViewById(R.id.npHeight)
        npWeight = findViewById(R.id.npWeight)

        cardLose = findViewById(R.id.cardLose)
        cardMaintain = findViewById(R.id.cardMaintain)
        cardGain = findViewById(R.id.cardGain)
        llPaceSection = findViewById(R.id.llPaceSection)
        tvMaintainHint = findViewById(R.id.tvMaintainHint)
        llCustomPace = findViewById(R.id.llCustomPace)
        etCustomPace = findViewById(R.id.etCustomPace)
        tvPaceFeedback = findViewById(R.id.tvPaceFeedback)

        tvSumGoal = findViewById(R.id.tvSumGoal)
        tvSumWeight = findViewById(R.id.tvSumWeight)
        tvSumTarget = findViewById(R.id.tvSumTarget)
        tvSumMaintenance = findViewById(R.id.tvSumMaintenance)
        tvSumPace = findViewById(R.id.tvSumPace)
        llSumPaceRow = findViewById(R.id.llSumPaceRow)
        tvSumNote = findViewById(R.id.tvSumNote)
    }

    // ---------- Page 1: gender ----------

    private fun setupGender() {
        cardMale.setOnClickListener { gender = "Male"; renderGender() }
        cardFemale.setOnClickListener { gender = "Female"; renderGender() }
        renderGender()
    }

    private fun renderGender() {
        setCardSelected(cardMale, gender == "Male")
        setCardSelected(cardFemale, gender == "Female")
        tvMaleCheck.visibility = if (gender == "Male") View.VISIBLE else View.INVISIBLE
        tvFemaleCheck.visibility = if (gender == "Female") View.VISIBLE else View.INVISIBLE
    }

    // ---------- Pages 2 and 3: scroll pickers ----------

    private fun setupPickers() {
        styleWheel(npAge, 32f)
        npAge.minValue = AGE_MIN
        npAge.maxValue = AGE_MAX
        npAge.value = 20

        styleWheel(npHeight, 22f)
        npHeight.minValue = HEIGHT_MIN
        npHeight.maxValue = HEIGHT_MAX
        npHeight.value = 170

        styleWheel(npWeight, 22f)
        npWeight.minValue = 0
        npWeight.maxValue = weightLabels.size - 1
        npWeight.displayedValues = weightLabels
        npWeight.value = ((65.0 - WEIGHT_MIN) / WEIGHT_STEP).roundToInt()
    }

    private fun styleWheel(np: NumberPicker, textSizeSp: Float) {
        np.wrapSelectorWheel = false
        np.textColor = ContextCompat.getColor(this, R.color.mealzy_text)
        np.textSize = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_SP, textSizeSp, resources.displayMetrics
        )
        // The mint band behind the picker marks the selected row, so hide the default lines.
        np.selectionDividerHeight = 0
    }

    private fun currentWeight(): Double = WEIGHT_MIN + npWeight.value * WEIGHT_STEP

    // ---------- Page 4: activity level ----------

    private fun setupActivityOptions() {
        activityRows = addOptionRows(
            findViewById(R.id.llActivityOptions),
            activityOptions
        ) { index ->
            activityLevel = activityOptions[index].first
            renderActivity()
        }
        renderActivity()
    }

    private fun renderActivity() {
        activityRows.forEachIndexed { i, row ->
            setRowSelected(row, activityOptions[i].first == activityLevel)
        }
    }

    // ---------- Page 5: goal type + pace ----------

    private fun setupGoal() {
        cardLose.setOnClickListener { goalType = GOAL_LOSE; renderGoal() }
        cardMaintain.setOnClickListener { goalType = GOAL_MAINTAIN; renderGoal() }
        cardGain.setOnClickListener { goalType = GOAL_GAIN; renderGoal() }

        // Four quick picks, then a "Custom pace" row at index paceValues.size.
        val items = paceValues.map {
            Triple<String, String?, String?>("${formatNum(it)} kg per week", null, null)
        } + Triple<String, String?, String?>(
            "Custom pace",
            null,
            "Choose your own, ${formatNum(CalorieCalculator.PACE_MIN)} to " +
                    "${formatNum(CalorieCalculator.PACE_MAX)} kg per week"
        )

        paceRows = addOptionRows(findViewById(R.id.llPaceOptions), items) { index ->
            if (index < paceValues.size) {
                paceIsCustom = false
                pace = paceValues[index]
            } else {
                paceIsCustom = true
                if (etCustomPace.text.isNullOrEmpty()) {
                    etCustomPace.setText(formatNum(pace)) // start from the current pace
                } else {
                    customPaceValue()?.let { pace = it }
                }
            }
            renderPace()
        }

        etCustomPace.doAfterTextChanged {
            if (paceIsCustom) {
                customPaceValue()?.let { pace = it }
                renderPaceFeedback()
            }
        }

        renderPace()
        renderGoal()
    }

    private fun renderGoal() {
        setCardSelected(cardLose, goalType == GOAL_LOSE)
        setCardSelected(cardMaintain, goalType == GOAL_MAINTAIN)
        setCardSelected(cardGain, goalType == GOAL_GAIN)

        val hasPace = goalType == GOAL_LOSE || goalType == GOAL_GAIN
        llPaceSection.visibility = if (hasPace) View.VISIBLE else View.GONE
        tvMaintainHint.visibility = if (goalType == GOAL_MAINTAIN) View.VISIBLE else View.GONE
        renderPaceFeedback()
    }

    private fun renderPace() {
        val selected = if (paceIsCustom) paceValues.size else paceValues.indexOf(pace)
        paceRows.forEachIndexed { i, row -> setRowSelected(row, i == selected) }
        llCustomPace.visibility = if (paceIsCustom) View.VISIBLE else View.GONE
        renderPaceFeedback()
    }

    /** The custom field's value, or null when empty or outside the allowed range. */
    private fun customPaceValue(): Double? =
        etCustomPace.text.toString().trim().replace(',', '.').toDoubleOrNull()
            ?.takeIf { it >= CalorieCalculator.PACE_MIN && it <= CalorieCalculator.PACE_MAX }

    private fun currentMaintenance(): Double? {
        val g = gender ?: return null
        val a = activityLevel ?: return null
        return CalorieCalculator.tdee(
            CalorieCalculator.bmr(g, currentWeight(), npHeight.value.toDouble(), npAge.value), a
        )
    }

    /** Refreshes the message under the pace options and the label of the main button. */
    private fun renderPaceFeedback() {
        safePaceOffer = null
        updatePaceMessage()
        updateNextButton()
    }

    /** Live message: what the pace gives, or why the floor applies. Sets [safePaceOffer] when needed. */
    private fun updatePaceMessage() {
        val type = goalType
        val g = gender
        val maintenance = currentMaintenance()
        if ((type != GOAL_LOSE && type != GOAL_GAIN) || g == null || maintenance == null) {
            tvPaceFeedback.visibility = View.GONE
            return
        }

        if (paceIsCustom && customPaceValue() == null) {
            showPaceMessage(
                "Enter a pace between ${formatNum(CalorieCalculator.PACE_MIN)} and " +
                        "${formatNum(CalorieCalculator.PACE_MAX)} kg/week.",
                Tone.ERROR
            )
            return
        }

        val check = CalorieCalculator.checkPace(g, maintenance, type, pace)
        when {
            !check.belowFloor ->
                showPaceMessage("This gives you about ${formatInt(check.targetKcal)} kcal/day.", Tone.INFO)

            check.safePace >= CalorieCalculator.PACE_MIN -> {
                showPaceMessage(
                    "At this pace your target would be ${formatInt(check.targetKcal)} kcal, below the " +
                            "${formatInt(check.floorKcal)} kcal minimum. Your fastest safe pace is " +
                            "${formatNum(check.safePace)} kg/week.",
                    Tone.WARNING
                )
                safePaceOffer = check.safePace
            }

            else -> showPaceMessage(
                "Your maintenance calories are very close to the ${formatInt(check.floorKcal)} kcal " +
                        "minimum, so a safe weight-loss pace isn't available. Your target will be set to the minimum.",
                Tone.WARNING
            )
        }
    }

    private fun showPaceMessage(message: String, tone: Tone) {
        tvPaceFeedback.text = message
        when (tone) {
            Tone.INFO -> {
                tvPaceFeedback.setBackgroundResource(R.drawable.bg_card_mint)
                tvPaceFeedback.setTextColor(ContextCompat.getColor(this, R.color.mealzy_text))
            }
            Tone.WARNING -> {
                tvPaceFeedback.setBackgroundResource(R.drawable.bg_warning)
                tvPaceFeedback.setTextColor(Color.parseColor("#7A5B00"))
            }
            Tone.ERROR -> {
                tvPaceFeedback.setBackgroundResource(R.drawable.bg_error)
                tvPaceFeedback.setTextColor(ContextCompat.getColor(this, R.color.mealzy_danger))
            }
        }
        tvPaceFeedback.visibility = View.VISIBLE
    }

    /** Picks the safe pace the Next button offered: a preset if it matches one, otherwise custom. */
    private fun applySafePace(safe: Double) {
        val presetIndex = paceValues.indexOfFirst { abs(it - safe) < 0.001 }
        if (presetIndex >= 0) {
            paceIsCustom = false
            pace = paceValues[presetIndex]
        } else {
            paceIsCustom = true
            pace = safe
            etCustomPace.setText(formatNum(safe))
        }
        renderPace()
    }

    /** Next / Finish normally; "Use fastest safe pace" while the pace is under the calorie floor. */
    private fun updateNextButton() {
        val offer = safePaceOffer
        btnNext.text = when {
            step == STEP_GOAL && offer != null -> "Use fastest safe pace (${formatNum(offer)} kg/week)"
            step == TOTAL_STEPS - 1 -> "Finish"
            else -> "Next  →"
        }
    }

    // ---------- Page 6: summary ----------

    private fun buildPlan(): Plan? {
        val g = gender ?: return null
        val a = activityLevel ?: return null
        val type = goalType ?: return null

        val age = npAge.value
        val height = npHeight.value.toDouble()
        val weight = currentWeight()
        val speed = if (type == GOAL_MAINTAIN) 0.0 else pace

        val maintenance = CalorieCalculator.tdee(
            CalorieCalculator.bmr(g, weight, height, age), a
        )
        // The calculator only needs the direction of the goal, not a real target weight.
        val direction = when (type) {
            GOAL_LOSE -> -1.0
            GOAL_GAIN -> 1.0
            else -> 0.0
        }
        val result = CalorieCalculator.dailyGoal(
            g, weight, height, age, a, weight + direction, speed
        )
        val effective = if (type == GOAL_MAINTAIN) 0.0
        else CalorieCalculator.effectivePace(g, maintenance, result, speed)

        return Plan(g, age, height, weight, type, speed, effective, a, maintenance, result)
    }

    private fun renderSummary() {
        val plan = buildPlan() ?: return

        tvSumGoal.text = plan.goalType
        tvSumWeight.text = "${formatNum(plan.weight)} kg"
        tvSumTarget.text = formatInt(plan.result.kcal)
        tvSumMaintenance.text = "${formatInt(plan.maintenance.roundToInt())} kcal"

        llSumPaceRow.visibility =
            if (plan.goalType == GOAL_MAINTAIN) View.GONE else View.VISIBLE
        tvSumNote.visibility = if (plan.result.hitFloor) View.VISIBLE else View.GONE

        tvSumPace.text = if (plan.result.hitFloor) {
            "≈ ${formatNum(plan.effectiveSpeed)} kg/week (adjusted)"
        } else {
            "${formatNum(plan.speed)} kg/week"
        }
    }

    // ---------- Navigation ----------

    private fun onNext() {
        // Under the calorie floor, the button applies the safe pace first; the next tap moves on.
        val offer = safePaceOffer
        if (step == STEP_GOAL && offer != null) {
            applySafePace(offer)
            return
        }

        if (!validateStep()) return
        if (step == STEP_SUMMARY) save() else showStep(step + 1)
    }

    private fun goBack() {
        if (step > 0) showStep(step - 1)
    }

    private fun validateStep(): Boolean {
        val hasPace = goalType == GOAL_LOSE || goalType == GOAL_GAIN
        val message = when {
            step == STEP_GENDER && gender == null -> "Please select your gender"
            step == STEP_ACTIVITY && activityLevel == null -> "Please choose your activity level"
            step == STEP_GOAL && goalType == null -> "Please select your goal"
            step == STEP_GOAL && hasPace && paceIsCustom && customPaceValue() == null ->
                "Enter a pace between ${formatNum(CalorieCalculator.PACE_MIN)} and " +
                        "${formatNum(CalorieCalculator.PACE_MAX)} kg/week"
            else -> return true
        }
        toast(message)
        return false
    }

    private fun showStep(newStep: Int) {
        step = newStep
        findViewById<View>(R.id.svInfos).scrollTo(0, 0) // each page starts at the top

        pages.forEachIndexed { i, page ->
            page.visibility = if (i == step) View.VISIBLE else View.GONE
        }
        pages[step].alpha = 0f
        pages[step].animate().alpha(1f).setDuration(200).start()

        if (step == STEP_GOAL) renderPaceFeedback() // gender, age, weight and activity are known by now
        if (step == STEP_SUMMARY) renderSummary()

        pbProgress.setProgressCompat(step + 1, true)
        tvStep.text = "${step + 1} / $TOTAL_STEPS"

        val last = step == TOTAL_STEPS - 1
        tvGoBack.visibility = if (last) View.VISIBLE else View.GONE
        btnBack.visibility = if (step == 0) View.INVISIBLE else View.VISIBLE
        backCallback.isEnabled = step > 0
        updateNextButton()
    }

    // ---------- Save ----------

    private fun save() {
        val user = FirebaseAuth.getInstance().currentUser
        if (user == null) {
            toast("Please log in again")
            return
        }
        val plan = buildPlan() ?: return

        // goalType replaces goalWeight. weeklySpeed is the pace the user actually gets
        // (the safe maximum when the calorie floor applied). Maintain stores 0.
        val userData = hashMapOf<String, Any>(
            "gender" to plan.gender,
            "age" to plan.age,
            "activityLevel" to plan.activity,
            "weight" to plan.weight,
            "height" to plan.height,
            "goalType" to plan.goalType,
            "weeklySpeed" to plan.effectiveSpeed,
            "dailyCalorieGoal" to plan.result.kcal,
            "profileCompleted" to true
        )

        btnNext.isEnabled = false
        tvGoBack.isEnabled = false

        // set + merge keeps fullName / email / username and works even if the document is missing.
        FirebaseFirestore.getInstance()
            .collection("users")
            .document(user.uid)
            .set(userData, SetOptions.merge())
            .addOnSuccessListener {
                // Splash plays first; it then routes to the home page because
                // profileCompleted is now true.
                val intent = Intent(this, SplashActivity::class.java)
                intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                startActivity(intent)
                finish()
            }
            .addOnFailureListener { error ->
                btnNext.isEnabled = true
                tvGoBack.isEnabled = true
                Toast.makeText(
                    this,
                    "Unable to save information: ${error.message}",
                    Toast.LENGTH_LONG
                ).show()
            }
    }

    // ---------- Shared UI helpers ----------

    /** Inflates one item_option_row per entry. Items are (title, emoji icon, description). */
    private fun addOptionRows(
        container: LinearLayout,
        items: List<Triple<String, String?, String?>>,
        onPick: (Int) -> Unit
    ): List<View> {
        val rows = ArrayList<View>()
        items.forEachIndexed { index, (title, icon, sub) ->
            val row = layoutInflater.inflate(R.layout.item_option_row, container, false)
            row.findViewById<TextView>(R.id.tvOptTitle).text = title

            val tvIcon = row.findViewById<TextView>(R.id.tvOptIcon)
            if (icon == null) tvIcon.visibility = View.GONE else tvIcon.text = icon

            val tvSub = row.findViewById<TextView>(R.id.tvOptSub)
            if (sub == null) tvSub.visibility = View.GONE else tvSub.text = sub

            row.setOnClickListener { onPick(index) }
            container.addView(row)
            rows.add(row)
        }
        return rows
    }

    private fun setCardSelected(card: View, selected: Boolean) {
        card.setBackgroundResource(
            if (selected) R.drawable.bg_option_selected else R.drawable.bg_card
        )
    }

    private fun setRowSelected(row: View, selected: Boolean) {
        setCardSelected(row, selected)
        row.findViewById<View>(R.id.tvOptCheck).visibility =
            if (selected) View.VISIBLE else View.INVISIBLE
    }

    /** 1.0 -> "1", 0.5 -> "0.5", 0.25 -> "0.25" */
    private fun formatNum(v: Double): String =
        if (v == v.toLong().toDouble()) v.toLong().toString()
        else String.format(Locale.US, "%.2f", v).trimEnd('0').trimEnd('.')

    private fun formatInt(n: Int): String = String.format(Locale.US, "%,d", n)

    private fun toast(message: String) =
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
}