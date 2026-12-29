package com.mealzy.app.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mealzy.app.data.NotSignedInException
import com.mealzy.app.data.UserProfile
import com.mealzy.app.data.UserRepository
import com.mealzy.app.data.WeightEntry
import com.mealzy.app.data.WeightRepository
import com.mealzy.app.domain.BodyProfile
import com.mealzy.app.domain.CalorieCalculator
import com.mealzy.app.domain.GoalPlan
import com.mealzy.app.domain.GoalPlanner
import com.mealzy.app.domain.GoalSafety
import com.mealzy.app.domain.ProfileLimits
import com.mealzy.app.ui.common.attempt
import java.time.LocalDate
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What is typed and chosen on the screen. Null means empty or not a number. */
data class ProfileForm(
    val name: String,
    val gender: String,
    val age: Int?,
    val heightCm: Double?,
    val weightKg: Double?,
    val activityLevel: String,
    val goalType: String,
    /** Null when the typed pace is outside the allowed range. */
    val pace: Double?
) {
    val hasPace: Boolean get() = CalorieCalculator.needsPace(goalType)

    /** The goal this form gives, or null while something needed for it is missing. */
    fun plan(): GoalPlan? {
        val pace = if (hasPace) pace ?: return null else 0.0
        if (age == null || heightCm == null || weightKg == null) return null
        if (age <= 0 || heightCm <= 0 || weightKg <= 0) return null
        return GoalPlanner.plan(
            BodyProfile(gender, age, heightCm, weightKg, activityLevel), goalType, pace
        )
    }
}

data class EditProfileUiState(
    /** Null until loaded, so a blank form can never be saved. */
    val profile: UserProfile? = null,
    val saving: Boolean = false
) {
    val canSave: Boolean get() = profile != null && !saving
}

enum class ProfileProblem { NAME, MISSING_FIELDS, AGE, WEIGHT, HEIGHT, PACE }

sealed interface EditProfileEvent {
    data class Invalid(val problem: ProfileProblem) : EditProfileEvent
    data class Blocked(val block: GoalSafety.Block) : EditProfileEvent

    /** The target is under the recommended minimum: ask, then save again with confirmed = true. */
    data class ConfirmLowTarget(val form: ProfileForm, val plan: GoalPlan) : EditProfileEvent
    data class Saved(val targetKcal: Int) : EditProfileEvent
    data class SaveFailed(val cause: Throwable) : EditProfileEvent
    data class LoadFailed(val cause: Throwable) : EditProfileEvent
}

class EditProfileViewModel(
    private val users: UserRepository,
    private val weights: WeightRepository,
    private val now: () -> LocalDate = LocalDate::now
) : ViewModel() {

    private val _state = MutableStateFlow(EditProfileUiState())
    val state = _state.asStateFlow()

    private val _events = Channel<EditProfileEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    /** True once the fields are filled in; after a rotation they keep what the user typed. */
    var prefilled = false

    init {
        viewModelScope.launch {
            attempt { users.profile() }
                .onSuccess { profile -> _state.update { it.copy(profile = profile) } }
                .onFailure {
                    if (it !is NotSignedInException) _events.send(EditProfileEvent.LoadFailed(it))
                }
        }
    }

    fun save(input: ProfileForm, confirmed: Boolean = false) {
        if (!_state.value.canSave) return
        val form = input.copy(name = input.name.trim().take(ProfileLimits.NAME_LENGTH))
        problemWith(form)?.let {
            _events.trySend(EditProfileEvent.Invalid(it))
            return
        }
        val plan = form.plan() ?: return
        when {
            plan.block != null -> _events.trySend(EditProfileEvent.Blocked(plan.block))
            plan.belowFloor && !confirmed ->
                _events.trySend(EditProfileEvent.ConfirmLowTarget(form, plan))
            else -> write(plan, form.name)
        }
    }

    private fun write(plan: GoalPlan, name: String) {
        _state.update { it.copy(saving = true) }
        viewModelScope.launch {
            attempt { users.savePlan(plan, name) }
                .onSuccess {
                    val kg = plan.body.weightKg
                    // Part of the weight log too, but the profile is saved even if that fails.
                    if (kg != _state.value.profile?.weightKg) {
                        attempt { weights.save(WeightEntry(now(), kg)) }
                    }
                    _events.send(EditProfileEvent.Saved(plan.targetKcal))
                }
                .onFailure {
                    _state.update { state -> state.copy(saving = false) }
                    _events.send(EditProfileEvent.SaveFailed(it))
                }
        }
    }

    private fun problemWith(form: ProfileForm): ProfileProblem? = when {
        form.name.isEmpty() -> ProfileProblem.NAME
        form.age == null || form.weightKg == null || form.heightCm == null ->
            ProfileProblem.MISSING_FIELDS
        form.age !in ProfileLimits.AGE_MIN..ProfileLimits.AGE_MAX -> ProfileProblem.AGE
        form.weightKg !in ProfileLimits.WEIGHT_MIN..ProfileLimits.WEIGHT_MAX -> ProfileProblem.WEIGHT
        form.heightCm !in ProfileLimits.HEIGHT_MIN.toDouble()..ProfileLimits.HEIGHT_MAX.toDouble() ->
            ProfileProblem.HEIGHT
        form.hasPace && form.pace == null -> ProfileProblem.PACE
        else -> null
    }
}
