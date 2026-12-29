package com.mealzy.app.ui.weight

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mealzy.app.data.UserRepository
import com.mealzy.app.data.WeightEntry
import com.mealzy.app.data.WeightRepository
import com.mealzy.app.domain.GoalPlan
import com.mealzy.app.domain.GoalSafety
import com.mealzy.app.domain.ProfileLimits
import com.mealzy.app.ui.common.attempt
import com.mealzy.app.ui.common.orNullOnError
import com.mealzy.app.ui.common.whileVisible
import java.time.LocalDate
import kotlin.math.abs
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface WeightEvent {
    data class Saved(val entry: WeightEntry) : WeightEvent
    data object Deleted : WeightEvent

    /** The new weight changes the calorie goal. Call applyGoal(plan) when the user agrees. */
    data class OfferGoal(val plan: GoalPlan, val currentKcal: Int) : WeightEvent

    /** The recalculated target is under the recommended minimum: ask, then apply with confirmed = true. */
    data class ConfirmLowTarget(val plan: GoalPlan) : WeightEvent
    data class GoalBlocked(val block: GoalSafety.Block) : WeightEvent
    data class GoalUpdated(val targetKcal: Int) : WeightEvent
    data class Failed(val what: String, val cause: Throwable) : WeightEvent
}

class WeightViewModel(
    private val weights: WeightRepository,
    private val users: UserRepository,
    private val now: () -> LocalDate = LocalDate::now
) : ViewModel() {

    private val _events = Channel<WeightEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    val today: LocalDate get() = now()

    /** Newest first. Null until loaded. */
    val entries: StateFlow<List<WeightEntry>?> = weights.observeRecent(RECENT)
        .orNullOnError { _events.send(WeightEvent.Failed("Couldn't load your weight", it)) }
        .stateIn(viewModelScope, whileVisible, null)

    fun save(date: LocalDate, kg: Double) {
        if (date > now() || kg !in ProfileLimits.WEIGHT_MIN..ProfileLimits.WEIGHT_MAX) return
        val entry = WeightEntry(date, kg)
        viewModelScope.launch {
            attempt {
                val newest = if (date < now()) newestOrProfile() else null
                weights.save(entry)
                newest
            }
                .onSuccess { newest ->
                    _events.send(WeightEvent.Saved(entry))
                    // An entry for an earlier day fills in the log but isn't the current weight.
                    if (newest == null || newest.date <= date) useAsCurrent(kg)
                }
                .onFailure { _events.send(WeightEvent.Failed("Couldn't save your weight", it)) }
        }
    }

    fun delete(entry: WeightEntry) {
        viewModelScope.launch {
            attempt { weights.delete(entry.date) }
                .onSuccess {
                    _events.send(WeightEvent.Deleted)
                    val newest = attempt { weights.latest() }.getOrNull()
                    newest?.takeIf { it.date < entry.date }?.let { useAsCurrent(it.kg) }
                }
                .onFailure { _events.send(WeightEvent.Failed("Couldn't delete this entry", it)) }
        }
    }

    /**
     * The newest entry, asked from the log itself: the list on screen may not have loaded yet. Accounts from before the weight log have a weight in the profile but no entries. It goes in as
     * today's entry first, or the first entry for a past day would become the current weight.
     */
    private suspend fun newestOrProfile(): WeightEntry? = weights.latest()
        ?: users.profile().weightKg?.let { kg -> WeightEntry(now(), kg).also { weights.save(it) } }

    /** Saves [kg] in the profile and offers a new calorie goal when it makes a difference. */
    private suspend fun useAsCurrent(kg: Double) {
        attempt {
            users.saveWeight(kg)
            val profile = users.profile()
            val plan = profile.planAt(kg) ?: return
            when {
                abs(plan.targetKcal - profile.calorieGoal) < MIN_GOAL_CHANGE -> Unit
                plan.block != null -> _events.send(WeightEvent.GoalBlocked(plan.block))
                else -> _events.send(WeightEvent.OfferGoal(plan, profile.calorieGoal))
            }
        }.onFailure { _events.send(WeightEvent.Failed("Couldn't update your profile", it)) }
    }

    fun applyGoal(plan: GoalPlan, confirmed: Boolean = false) {
        if (plan.belowFloor && !confirmed) {
            _events.trySend(WeightEvent.ConfirmLowTarget(plan))
            return
        }
        viewModelScope.launch {
            attempt { users.savePlan(plan) }
                .onSuccess { _events.send(WeightEvent.GoalUpdated(plan.targetKcal)) }
                .onFailure { _events.send(WeightEvent.Failed("Couldn't update your goal", it)) }
        }
    }

    companion object {
        /** How many entries the list and charts show. */
        const val RECENT = 90L

        /** Smaller differences aren't worth a question. */
        const val MIN_GOAL_CHANGE = 10
    }
}
