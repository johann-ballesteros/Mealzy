package com.mealzy.app.ui.profile

import android.os.Bundle
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.Spinner
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import com.mealzy.app.R
import com.mealzy.app.data.UserProfile
import com.mealzy.app.domain.ActivityLevel
import com.mealzy.app.domain.CalorieCalculator
import com.mealzy.app.domain.Genders
import com.mealzy.app.domain.GoalPlanner
import com.mealzy.app.domain.ProfileLimits
import com.mealzy.app.domain.formatNumber
import com.mealzy.app.domain.toDecimalOrNull
import com.mealzy.app.ui.Router
import com.mealzy.app.ui.common.AppDialog
import com.mealzy.app.ui.common.AppToast
import com.mealzy.app.ui.common.WeightLossWarning
import com.mealzy.app.ui.common.collectWhileStarted
import com.mealzy.app.ui.common.formatInt
import com.mealzy.app.ui.common.paceRangeMessage
import com.mealzy.app.ui.common.padForSystemBars
import com.mealzy.app.ui.common.screenViewModel
import com.mealzy.app.ui.common.showPace
import kotlin.math.abs

class EditProfileActivity : AppCompatActivity() {

    private val viewModel by screenViewModel { EditProfileViewModel(it.users, it.weights) }

    private val speedValues = CalorieCalculator.PACE_PRESETS // followed by "Custom pace"
    private val customIndex = speedValues.size
    private val activityLabels = ActivityLevel.entries.map { it.label }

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
    private lateinit var spActivity: Spinner
    private lateinit var btnSave: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_edit_profile)
        padForSystemBars()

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
        spActivity = findViewById(R.id.spEditActivity)
        btnSave = findViewById(R.id.btnSaveProfile)

        findViewById<ImageButton>(R.id.btnEditBack).setOnClickListener { finish() }
        btnSave.setOnClickListener { viewModel.save(readForm()) }

        spGender.fill(Genders.ALL)
        spActivity.fill(activityLabels)
        spGoal.fill(CalorieCalculator.GOAL_TYPES)
        spSpeed.fill(speedValues.map { "${formatNumber(it)} kg per week" } + "Custom pace")

        // Anything that changes the maintenance calories or the pace refreshes the live message.
        etAge.doAfterTextChanged { refreshPace() }
        etWeight.doAfterTextChanged { refreshPace() }
        etHeight.doAfterTextChanged { refreshPace() }
        etCustomPace.doAfterTextChanged { refreshPace() }
        spGender.onPick { refreshPace() }
        spGoal.onPick { refreshPace() }
        spSpeed.onPick { refreshPace() }
        spActivity.onPick { refreshPace() }

        collectWhileStarted(viewModel.state) { state ->
            if (state.profile != null && !viewModel.prefilled) {
                viewModel.prefilled = true
                prefill(state.profile)
            }
            btnSave.isEnabled = state.canSave
            refreshPace()
        }
        collectWhileStarted(viewModel.events, ::onEvent)
    }

    override fun onStart() {
        super.onStart()
        Router.requireSignIn(this)
    }

    private fun Spinner.onPick(action: () -> Unit) {
        onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) =
                action()

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }
    }

    // ---------- Form ----------

    private fun prefill(profile: UserProfile) {
        etName.setText(profile.fullName)
        profile.age?.let { etAge.setText(it.toString()) }
        profile.weightKg?.let { etWeight.setText(formatNumber(it)) }
        profile.heightCm?.let { etHeight.setText(formatNumber(it)) }

        spGender.select(Genders.ALL, profile.gender)
        spActivity.select(activityLabels, profile.activityLevel)
        spGoal.select(CalorieCalculator.GOAL_TYPES, profile.goalType ?: CalorieCalculator.GOAL_MAINTAIN)

        val pace = profile.weeklySpeed?.takeIf { it > 0 } ?: DEFAULT_PACE
        val preset = speedValues.indexOfFirst { abs(it - pace) < 0.001 }
        spSpeed.setSelection(if (preset >= 0) preset else customIndex)
        if (preset < 0) etCustomPace.setText(formatNumber(pace))
    }

    private fun Spinner.fill(options: List<String>) {
        adapter = ArrayAdapter(this@EditProfileActivity, R.layout.item_spinner, options)
            .apply { setDropDownViewResource(R.layout.item_spinner_option) }
    }

    /** Selects [value], or the first option when it is not one of them. */
    private fun Spinner.select(options: List<String>, value: String?) =
        setSelection(options.indexOf(value).coerceAtLeast(0))

    private fun readForm() = ProfileForm(
        name = etName.text.toString(),
        gender = spGender.selectedItem.toString(),
        age = etAge.text.toString().trim().toIntOrNull(),
        heightCm = etHeight.text.toString().toDecimalOrNull(),
        weightKg = etWeight.text.toString().toDecimalOrNull(),
        activityLevel = spActivity.selectedItem.toString(),
        goalType = spGoal.selectedItem.toString(),
        pace = speedValues.getOrNull(spSpeed.selectedItemPosition)
            ?: GoalPlanner.parsePace(etCustomPace.text.toString())
    )

    /** Live message under the pace: what it gives, or why it is risky or not allowed. */
    private fun refreshPace() {
        val form = readForm()
        llPace.isVisible = form.hasPace
        etCustomPace.isVisible = spSpeed.selectedItemPosition == customIndex

        tvPaceInfo.showPace(form.hasPace, form.pace, form.plan())
    }

    // ---------- Results ----------

    private fun onEvent(event: EditProfileEvent) = when (event) {
        is EditProfileEvent.Invalid -> AppToast.warning(this, messageFor(event.problem))
        is EditProfileEvent.Blocked -> AppDialog.notice(
            this, R.drawable.ic_alert, "This goal isn't available",
            getString(event.block.message, event.block.limit)
        )
        is EditProfileEvent.ConfirmLowTarget ->
            WeightLossWarning.show(this, event.plan.targetKcal, event.plan.floorKcal) {
                viewModel.save(event.form, confirmed = true)
            }
        is EditProfileEvent.Saved -> {
            AppToast.postNext("Profile updated", "New daily goal: ${formatInt(event.targetKcal)} kcal")
            finish()
        }
        is EditProfileEvent.SaveFailed ->
            AppToast.error(this, "Couldn't save your profile", event.cause.message)
        is EditProfileEvent.LoadFailed ->
            AppToast.error(this, "Couldn't load your profile", event.cause.message)
    }

    private fun messageFor(problem: ProfileProblem): String = when (problem) {
        ProfileProblem.NAME -> "Please enter your name"
        ProfileProblem.MISSING_FIELDS -> "Please complete all fields"
        ProfileProblem.AGE ->
            "Please enter an age between ${ProfileLimits.AGE_MIN} and ${ProfileLimits.AGE_MAX}"
        ProfileProblem.WEIGHT ->
            "Please enter a weight between ${formatNumber(ProfileLimits.WEIGHT_MIN)} and " +
                "${formatNumber(ProfileLimits.WEIGHT_MAX)} kg"
        ProfileProblem.HEIGHT ->
            "Please enter a height between ${ProfileLimits.HEIGHT_MIN} and ${ProfileLimits.HEIGHT_MAX} cm"
        ProfileProblem.PACE -> paceRangeMessage()
    }

    private companion object {
        const val DEFAULT_PACE = 0.5
    }
}
