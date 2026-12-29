package com.mealzy.app.ui.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mealzy.app.data.UserRepository
import com.mealzy.app.data.WeightEntry
import com.mealzy.app.data.WeightRepository
import com.mealzy.app.domain.BodyProfile
import com.mealzy.app.domain.CalorieCalculator
import com.mealzy.app.domain.GoalPlan
import com.mealzy.app.domain.GoalPlanner
import com.mealzy.app.ui.common.attempt
import java.time.LocalDate
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class Step { GENDER, AGE, MEASURE, ACTIVITY, GOAL, SUMMARY }

data class OnboardingUiState(
    val step: Step = Step.GENDER,
    val gender: String? = null,
    val age: Int = 20,
    val heightCm: Int = 170,
    val weightKg: Double = 65.0,
    val activityLevel: String? = null,
    val goalType: String? = null,
    val presetPace: Double = 0.5,
    val customPaceChosen: Boolean = false,
    val customPaceText: String = "",
    val saving: Boolean = false
) {
    val hasPace: Boolean get() = CalorieCalculator.needsPace(goalType)

    /** Null when the custom pace is empty or outside the allowed range. */
    val pace: Double?
        get() = if (customPaceChosen) GoalPlanner.parsePace(customPaceText) else presetPace

    /** The goal these answers give, or null while something needed for it is missing. */
    val plan: GoalPlan?
        get() {
            val gender = gender ?: return null
            val activity = activityLevel ?: return null
            val goal = goalType ?: return null
            val pace = if (hasPace) pace ?: return null else 0.0
            return GoalPlanner.plan(
                BodyProfile(gender, age, heightCm.toDouble(), weightKg, activity), goal, pace
            )
        }
}

enum class StepProblem { GENDER, ACTIVITY, GOAL, PACE, GOAL_BLOCKED }

sealed interface OnboardingEvent {
    data class Invalid(val problem: StepProblem) : OnboardingEvent

    /** The target is under the recommended minimum: ask, then call next(confirmed = true). */
    data class ConfirmLowTarget(val plan: GoalPlan) : OnboardingEvent
    data object Saved : OnboardingEvent
    data class SaveFailed(val cause: Throwable) : OnboardingEvent
}

class OnboardingViewModel(
    private val users: UserRepository,
    private val weights: WeightRepository,
    private val now: () -> LocalDate = LocalDate::now
) : ViewModel() {

    private val _state = MutableStateFlow(OnboardingUiState())
    val state = _state.asStateFlow()

    private val _events = Channel<OnboardingEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    fun setGender(value: String) = _state.update { it.copy(gender = value) }
    fun setAge(value: Int) = _state.update { it.copy(age = value) }
    fun setHeight(value: Int) = _state.update { it.copy(heightCm = value) }
    fun setWeight(value: Double) = _state.update { it.copy(weightKg = value) }
    fun setActivityLevel(value: String) = _state.update { it.copy(activityLevel = value) }
    fun setGoalType(value: String) = _state.update { it.copy(goalType = value) }

    fun choosePace(value: Double) =
        _state.update { it.copy(presetPace = value, customPaceChosen = false) }

    fun chooseCustomPace() = _state.update { it.copy(customPaceChosen = true) }
    fun setCustomPaceText(value: String) = _state.update { it.copy(customPaceText = value) }

    fun back() = _state.update {
        if (it.saving || it.step == Step.GENDER) it else it.copy(step = Step.entries[it.step.ordinal - 1])
    }

    fun next(confirmed: Boolean = false) {
        val state = _state.value
        if (state.saving) return
        val problem = problemWith(state)
        val plan = state.plan
        when {
            problem != null -> _events.trySend(OnboardingEvent.Invalid(problem))
            state.step == Step.SUMMARY -> if (plan != null) save(plan)
            state.step == Step.GOAL && plan != null && plan.belowFloor && !confirmed ->
                _events.trySend(OnboardingEvent.ConfirmLowTarget(plan))
            else -> _state.update { it.copy(step = Step.entries[it.step.ordinal + 1]) }
        }
    }

    private fun problemWith(state: OnboardingUiState): StepProblem? = when {
        state.step == Step.GENDER && state.gender == null -> StepProblem.GENDER
        state.step == Step.ACTIVITY && state.activityLevel == null -> StepProblem.ACTIVITY
        state.step < Step.GOAL -> null
        state.goalType == null -> StepProblem.GOAL
        state.hasPace && state.pace == null -> StepProblem.PACE
        state.plan?.block != null -> StepProblem.GOAL_BLOCKED
        else -> null
    }

    private fun save(plan: GoalPlan) {
        _state.update { it.copy(saving = true) }
        viewModelScope.launch {
            attempt { users.savePlan(plan) }
                .onSuccess {
                    // The start of the weight log. Onboarding is finished even if this fails.
                    attempt { weights.save(WeightEntry(now(), plan.body.weightKg)) }
                    _events.send(OnboardingEvent.Saved)
                }
                .onFailure {
                    _state.update { state -> state.copy(saving = false) }
                    _events.send(OnboardingEvent.SaveFailed(it))
                }
        }
    }
}
