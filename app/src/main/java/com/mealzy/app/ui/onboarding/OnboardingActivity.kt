package com.mealzy.app.ui.onboarding

import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.util.TypedValue
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.NumberPicker
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import com.google.android.material.progressindicator.LinearProgressIndicator
import com.mealzy.app.R
import com.mealzy.app.domain.ActivityLevel
import com.mealzy.app.domain.CalorieCalculator
import com.mealzy.app.domain.CalorieCalculator.GOAL_GAIN
import com.mealzy.app.domain.CalorieCalculator.GOAL_LOSE
import com.mealzy.app.domain.CalorieCalculator.GOAL_MAINTAIN
import com.mealzy.app.domain.Genders
import com.mealzy.app.domain.GoalPlan
import com.mealzy.app.domain.ProfileLimits
import com.mealzy.app.domain.formatNumber
import com.mealzy.app.ui.Router
import com.mealzy.app.ui.common.AppToast
import com.mealzy.app.ui.common.Motion
import com.mealzy.app.ui.common.WeightLossWarning
import com.mealzy.app.ui.common.collectWhileStarted
import com.mealzy.app.ui.common.formatInt
import com.mealzy.app.ui.common.paceRangeMessage
import com.mealzy.app.ui.common.padForSystemBars
import com.mealzy.app.ui.common.screenViewModel
import com.mealzy.app.ui.common.showPace
import com.mealzy.app.ui.splash.SplashActivity
import java.util.Locale
import kotlin.math.roundToInt

/** Asks for measurements and a goal, one step per page, then shows and saves the calorie target. */
class OnboardingActivity : AppCompatActivity() {

    private companion object {
        val PAGE_TITLES = listOf(
            R.string.infos_gender_title, R.string.infos_age_title, R.string.infos_measure_title,
            R.string.infos_activity_title, R.string.infos_goal_title, R.string.infos_summary_title
        )
        const val WEIGHT_STEP = 0.5
    }

    private val viewModel by screenViewModel { OnboardingViewModel(it.users, it.weights) }

    // Title, emoji icon, description
    private val activityOptions = ActivityLevel.entries.map { level ->
        when (level) {
            ActivityLevel.SEDENTARY -> Triple(level.label, "🛋️", "Little or no exercise (0–1 days/week)")
            ActivityLevel.LIGHT -> Triple(level.label, "🚶", "Light exercise (1–2 days/week)")
            ActivityLevel.MODERATE -> Triple(level.label, "🚴", "Moderate exercise (3–5 days/week)")
            ActivityLevel.ACTIVE -> Triple(level.label, "🏃", "Hard exercise (6–7 days/week)")
            ActivityLevel.VERY_ACTIVE ->
                Triple(level.label, "🏆", "Very intense exercise or physical job")
        }
    }
    private val paceValues = CalorieCalculator.PACE_PRESETS

    private val weightLabels: Array<String> = Array(
        ((ProfileLimits.WEIGHT_MAX - ProfileLimits.WEIGHT_MIN) / WEIGHT_STEP).roundToInt() + 1
    ) { i -> String.format(Locale.US, "%.1f", ProfileLimits.WEIGHT_MIN + i * WEIGHT_STEP) }

    private var shownStep: Step? = null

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
    private lateinit var tvSumNote: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_onboarding)
        padForSystemBars()

        bindViews()
        cardMale.setOnClickListener { viewModel.setGender(Genders.MALE) }
        cardFemale.setOnClickListener { viewModel.setGender(Genders.FEMALE) }
        setupPickers()
        activityRows = addOptionRows(findViewById(R.id.llActivityOptions), activityOptions) { index ->
            viewModel.setActivityLevel(activityOptions[index].first)
        }
        setupGoal()

        backCallback = object : OnBackPressedCallback(false) {
            override fun handleOnBackPressed() = viewModel.back()
        }
        onBackPressedDispatcher.addCallback(this, backCallback)
        btnBack.setOnClickListener { viewModel.back() }
        tvGoBack.setOnClickListener { viewModel.back() }
        btnNext.setOnClickListener { viewModel.next() }
        pbProgress.max = Step.entries.size

        collectWhileStarted(viewModel.state, ::render)
        collectWhileStarted(viewModel.events, ::onEvent)
    }

    override fun onResume() {
        super.onResume()
        AppToast.showPending(this)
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

    // The wheels are only set here: moving them while the user scrolls would fight the scroll.
    private fun setupPickers() {
        val answers = viewModel.state.value

        styleWheel(npAge, 32f)
        npAge.minValue = ProfileLimits.AGE_MIN
        npAge.maxValue = ProfileLimits.AGE_MAX
        npAge.value = answers.age
        npAge.setOnValueChangedListener { _, _, value -> viewModel.setAge(value) }

        styleWheel(npHeight, 22f)
        npHeight.minValue = ProfileLimits.HEIGHT_MIN
        npHeight.maxValue = ProfileLimits.HEIGHT_MAX
        npHeight.value = answers.heightCm
        npHeight.setOnValueChangedListener { _, _, value -> viewModel.setHeight(value) }

        styleWheel(npWeight, 22f)
        npWeight.minValue = 0
        npWeight.maxValue = weightLabels.size - 1
        npWeight.displayedValues = weightLabels
        npWeight.value = ((answers.weightKg - ProfileLimits.WEIGHT_MIN) / WEIGHT_STEP).roundToInt()
        npWeight.setOnValueChangedListener { _, _, value ->
            viewModel.setWeight(ProfileLimits.WEIGHT_MIN + value * WEIGHT_STEP)
        }
    }

    private fun styleWheel(np: NumberPicker, textSizeSp: Float) {
        np.wrapSelectorWheel = false
        // These setters are public from Android 10; older versions keep the system look.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        np.textColor = ContextCompat.getColor(this, R.color.mealzy_text)
        np.textSize = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_SP, textSizeSp, resources.displayMetrics
        )
        // The mint band behind the picker marks the selected row, so hide the default lines.
        np.selectionDividerHeight = 0
    }

    private fun setupGoal() {
        cardLose.setOnClickListener { viewModel.setGoalType(GOAL_LOSE) }
        cardMaintain.setOnClickListener { viewModel.setGoalType(GOAL_MAINTAIN) }
        cardGain.setOnClickListener { viewModel.setGoalType(GOAL_GAIN) }

        // Four quick picks, then a "Custom pace" row at index paceValues.size.
        val items = paceValues.map {
            Triple<String, String?, String?>("${formatNumber(it)} kg per week", null, null)
        } + Triple<String, String?, String?>(
            "Custom pace",
            null,
            "Choose your own, ${formatNumber(CalorieCalculator.PACE_MIN)} to " +
                "${formatNumber(CalorieCalculator.PACE_MAX)} kg per week"
        )
        paceRows = addOptionRows(findViewById(R.id.llPaceOptions), items) { index ->
            if (index < paceValues.size) {
                viewModel.choosePace(paceValues[index])
            } else {
                viewModel.chooseCustomPace()
                if (etCustomPace.text.isNullOrEmpty()) { // start from the current pace
                    etCustomPace.setText(formatNumber(viewModel.state.value.presetPace))
                }
            }
        }
        etCustomPace.setText(viewModel.state.value.customPaceText)
        etCustomPace.doAfterTextChanged { viewModel.setCustomPaceText(it.toString()) }
    }

    // ---------- Rendering ----------

    private fun render(state: OnboardingUiState) {
        setCardSelected(cardMale, state.gender == Genders.MALE)
        setCardSelected(cardFemale, state.gender == Genders.FEMALE)
        tvMaleCheck.visibility = if (state.gender == Genders.MALE) View.VISIBLE else View.INVISIBLE
        tvFemaleCheck.visibility = if (state.gender == Genders.FEMALE) View.VISIBLE else View.INVISIBLE

        activityRows.forEachIndexed { i, row ->
            setRowSelected(row, activityOptions[i].first == state.activityLevel)
        }

        renderGoal(state)
        if (state.step == Step.SUMMARY) state.plan?.let(::renderSummary)
        if (state.step != shownStep) showStep(state.step)

        btnNext.isEnabled = !state.saving
        tvGoBack.isEnabled = !state.saving
    }

    private fun renderGoal(state: OnboardingUiState) {
        setCardSelected(cardLose, state.goalType == GOAL_LOSE)
        setCardSelected(cardMaintain, state.goalType == GOAL_MAINTAIN)
        setCardSelected(cardGain, state.goalType == GOAL_GAIN)
        llPaceSection.isVisible = state.hasPace
        tvMaintainHint.isVisible = state.goalType == GOAL_MAINTAIN

        val selected =
            if (state.customPaceChosen) paceValues.size else paceValues.indexOf(state.presetPace)
        paceRows.forEachIndexed { i, row -> setRowSelected(row, i == selected) }
        llCustomPace.isVisible = state.customPaceChosen

        tvPaceFeedback.showPace(state.hasPace, state.pace, state.plan)
    }

    private fun renderSummary(plan: GoalPlan) {
        tvSumGoal.text = plan.goalType
        tvSumWeight.text = "${formatNumber(plan.body.weightKg)} kg"
        tvSumTarget.text = formatInt(plan.targetKcal)
        tvSumMaintenance.text = "${formatInt(plan.maintenanceKcal)} kcal"

        llSumPaceRow.visibility = if (plan.goalType == GOAL_MAINTAIN) View.GONE else View.VISIBLE
        tvSumPace.text = "${formatNumber(plan.weeklySpeed)} kg/week"

        tvSumNote.isVisible = plan.belowFloor
        tvSumNote.text = "Your target is below the ${formatInt(plan.floorKcal)} kcal " +
            "minimum Mealzy recommends. ${WeightLossWarning.NNC_NOTE} " +
            "Consider consulting a doctor or registered nutritionist-dietitian."
    }

    private fun showStep(step: Step) {
        val before = shownStep
        shownStep = step
        val number = step.ordinal + 1
        val spoken = getString(R.string.step_of, number, Step.entries.size)
        // Screen readers read the title of a page when it appears.
        val title = getString(PAGE_TITLES[step.ordinal])
        ViewCompat.setAccessibilityPaneTitle(pages[step.ordinal], "$spoken. $title")
        findViewById<View>(R.id.svInfos).scrollTo(0, 0) // each page starts at the top

        pages.forEachIndexed { i, page ->
            page.isVisible = i == step.ordinal
        }
        if (before != null) Motion.slideIn(pages[step.ordinal], step.compareTo(before))

        pbProgress.setProgressCompat(number, true)
        tvStep.text = "$number / ${Step.entries.size}"
        tvStep.contentDescription = spoken

        val first = step == Step.GENDER
        val last = step == Step.SUMMARY
        tvGoBack.isVisible = last
        btnBack.visibility = if (first) View.INVISIBLE else View.VISIBLE
        backCallback.isEnabled = !first
        btnNext.text = if (last) "Finish" else "Next  →"
    }

    private fun onEvent(event: OnboardingEvent) {
        when (event) {
            is OnboardingEvent.Invalid -> {
                if (event.problem == StepProblem.GOAL_BLOCKED) revealPaceFeedback()
                AppToast.warning(this, messageFor(event.problem))
            }
            is OnboardingEvent.ConfirmLowTarget ->
                WeightLossWarning.show(this, event.plan.targetKcal, event.plan.floorKcal) {
                    viewModel.next(confirmed = true)
                }
            is OnboardingEvent.SaveFailed ->
                AppToast.error(this, "Couldn't save your plan", event.cause.message)
            // The splash plays once more and then opens Home, because the profile is complete now.
            OnboardingEvent.Saved -> Router.goTo(this, SplashActivity::class.java)
        }
    }

    private fun messageFor(problem: StepProblem): String = when (problem) {
        StepProblem.GENDER -> "Please select your gender"
        StepProblem.ACTIVITY -> "Please choose your activity level"
        StepProblem.GOAL -> "Please select your goal"
        StepProblem.PACE -> paceRangeMessage()
        StepProblem.GOAL_BLOCKED -> "This goal isn't available. See the note on this page."
    }

    /** The full reason is already on the page; make sure it can be seen. */
    private fun revealPaceFeedback() = tvPaceFeedback.post {
        tvPaceFeedback.requestRectangleOnScreen(
            Rect(0, 0, tvPaceFeedback.width, tvPaceFeedback.height)
        )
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
            if (icon == null) tvIcon.isVisible = false else tvIcon.text = icon

            val tvSub = row.findViewById<TextView>(R.id.tvOptSub)
            if (sub == null) tvSub.isVisible = false else tvSub.text = sub

            row.setOnClickListener { onPick(index) }
            container.addView(row)
            rows.add(row)
        }
        return rows
    }

    private fun setCardSelected(card: View, selected: Boolean) {
        card.isSelected = selected // screen readers say it
        card.setBackgroundResource(
            if (selected) R.drawable.bg_option_selected else R.drawable.bg_card
        )
    }

    private fun setRowSelected(row: View, selected: Boolean) {
        setCardSelected(row, selected)
        row.findViewById<View>(R.id.tvOptCheck).visibility =
            if (selected) View.VISIBLE else View.INVISIBLE
    }
}
