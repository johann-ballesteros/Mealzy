package com.mealzy.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mealzy.app.data.Meal
import com.mealzy.app.data.MealRepository
import com.mealzy.app.data.UserProfile
import com.mealzy.app.data.UserRepository
import com.mealzy.app.data.consumedTotal
import com.mealzy.app.domain.Macros
import com.mealzy.app.ui.common.attempt
import com.mealzy.app.ui.common.orNullOnError
import com.mealzy.app.ui.common.whileVisible
import java.time.LocalDate
import kotlin.math.roundToInt
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HomeUiState(
    val date: LocalDate,
    val today: LocalDate,
    /** Null until the profile and the meals of [date] have loaded. */
    val day: Day? = null
) {
    /** Meals can only be marked as consumed on the day itself. */
    val canConsume: Boolean get() = date == today

    data class Day(val firstName: String, val goal: Int, val meals: List<Meal>) {
        private val consumed = meals.consumedTotal()
        val consumedCount: Int = consumed.mealCount
        val consumedKcal: Int = consumed.kcal
        /** Null when no consumed meal has data. */
        val macros: Macros? = consumed.macros
        val mealsWithoutMacros: Int = consumed.mealCount - consumed.mealsWithMacros
        val remainingKcal: Int = goal - consumedKcal
        val percentOfGoal: Int = (consumedKcal * 100f / goal.coerceAtLeast(1)).roundToInt()
    }
}

sealed interface HomeEvent {
    data class Consumed(val name: String) : HomeEvent
    data class ConsumeFailed(val cause: Throwable) : HomeEvent
    data class LoadFailed(val what: String, val cause: Throwable) : HomeEvent
}

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModel(
    private val meals: MealRepository,
    private val users: UserRepository,
    initialDate: LocalDate? = null,
    private val now: () -> LocalDate = LocalDate::now
) : ViewModel() {

    private val _events = Channel<HomeEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    private val today = MutableStateFlow(now())
    private val date = MutableStateFlow(initialDate ?: today.value)

    private val profile: Flow<UserProfile?> = flowOfLoading("profile") { users.observeProfile() }

    private val dayMeals: Flow<Pair<LocalDate, List<Meal>>?> = date.flatMapLatest { day ->
        flowOfLoading("meals") { meals.observeDay(day).map { day to it } }
    }

    val state: StateFlow<HomeUiState> =
        combine(date, today, profile, dayMeals) { date, today, profile, loaded ->
            val day = if (profile == null || loaded?.first != date) null else HomeUiState.Day(
                firstName = profile.fullName.split(" ").first().ifEmpty { "User" },
                goal = profile.calorieGoal,
                meals = loaded.second
            )
            HomeUiState(date, today, day)
        }.stateIn(
            viewModelScope,
            whileVisible,
            HomeUiState(date.value, today.value)
        )

    /** Starts with null, and reports an error instead of failing. */
    private fun <T : Any> flowOfLoading(what: String, source: () -> Flow<T>): Flow<T?> =
        source().orNullOnError { _events.send(HomeEvent.LoadFailed(what, it)) }.onStart { emit(null) }

    fun selectDate(newDate: LocalDate) {
        date.value = newDate
    }

    fun moveDays(days: Long) = selectDate(date.value.plusDays(days))

    /** The day may have changed while the app was in the background. */
    fun refreshToday() {
        today.value = now()
    }

    fun consume(meal: Meal) {
        refreshToday()
        if (meal.date != today.value.toString()) return
        viewModelScope.launch {
            attempt { meals.markConsumed(meal.id) }
                .onSuccess { _events.send(HomeEvent.Consumed(meal.name)) }
                .onFailure { _events.send(HomeEvent.ConsumeFailed(it)) }
        }
    }
}
