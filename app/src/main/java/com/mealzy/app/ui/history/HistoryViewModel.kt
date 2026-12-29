package com.mealzy.app.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mealzy.app.data.Meal
import com.mealzy.app.data.MealRepository
import com.mealzy.app.data.UserProfile
import com.mealzy.app.data.UserRepository
import com.mealzy.app.data.WeightEntry
import com.mealzy.app.data.WeightRepository
import com.mealzy.app.data.consumedTotal
import com.mealzy.app.ui.common.attempt
import com.mealzy.app.ui.common.orNullOnError
import com.mealzy.app.ui.common.whileVisible
import com.mealzy.app.ui.weight.WeightViewModel
import java.time.DayOfWeek
import java.time.LocalDate
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DayTotal(
    val date: String,      // "yyyy-MM-dd"
    val kcal: Int,
    val mealCount: Int
)

data class HistoryUiState(
    val today: LocalDate,
    /** The Monday of the week shown in the chart. */
    val weekStart: LocalDate = today.with(DayOfWeek.MONDAY),
    /** Days with consumed meals, newest first. Null until loaded. */
    val days: List<DayTotal>? = null,
    val goal: Int = UserProfile.DEFAULT_CALORIE_GOAL,
    /** How many days back [days] reaches. */
    val windowDays: Long = HistoryViewModel.WINDOW_DAYS,
    val loading: Boolean = false,
    val hasOlder: Boolean = false
) {
    /** Monday to Sunday. Null for a day without consumed meals. */
    val week: List<Pair<LocalDate, DayTotal?>>
        get() {
            val byDate = days.orEmpty().associateBy { it.date }
            return (0L..6L).map { weekStart.plusDays(it) }.map { it to byDate[it.toString()] }
        }

    /** False while the shown week still has to be loaded, and after that failed. */
    val weekLoaded: Boolean
        get() = days != null && (!hasOlder || weekStart >= today.minusDays(windowDays - 1))

    val hasNextWeek: Boolean get() = weekStart.plusDays(7) <= today
    val hasPreviousWeek: Boolean
        get() = hasOlder || days.orEmpty().any { it.date < weekStart.toString() }
}

data class HistoryError(val what: String, val cause: Throwable)

/** History is read in windows of days, so opening it never downloads every meal ever logged. */
class HistoryViewModel(
    private val meals: MealRepository,
    private val users: UserRepository,
    weights: WeightRepository,
    private val now: () -> LocalDate = LocalDate::now
) : ViewModel() {

    private val _state = MutableStateFlow(HistoryUiState(today = now()))
    val state = _state.asStateFlow()

    private val _loadErrors = Channel<HistoryError>(Channel.BUFFERED)
    val loadErrors = _loadErrors.receiveAsFlow()

    /** Newest first. Null until loaded. */
    val weights: StateFlow<List<WeightEntry>?> = weights.observeRecent(WeightViewModel.RECENT)
        .orNullOnError { _loadErrors.send(HistoryError("Couldn't load your weight", it)) }
        .stateIn(viewModelScope, whileVisible, null)

    private var job: Job? = null

    fun showPreviousWeek() {
        val state = _state.value
        if (!state.hasPreviousWeek) return
        val start = state.weekStart.minusDays(7)
        _state.update { it.copy(weekStart = start) }
        if (!_state.value.weekLoaded) refresh()
    }

    fun showNextWeek() = _state.update {
        if (it.hasNextWeek) it.copy(weekStart = it.weekStart.plusDays(7)) else it
    }

    fun showOlder() = load(_state.value.windowDays + WINDOW_DAYS)

    /** Loads what is on screen again, and the shown week if it is older than that. */
    fun refresh() {
        val state = _state.value
        var window = state.windowDays
        while (state.hasOlder && state.weekStart < now().minusDays(window - 1)) window += WINDOW_DAYS
        load(window)
    }

    private fun load(windowDays: Long) {
        job?.cancel() // a newer load replaces this one
        val today = now()
        _state.update { it.copy(loading = true) }
        job = viewModelScope.launch {
            val from = today.minusDays(windowDays - 1)
            attempt {
                coroutineScope {
                    val older = async { attempt { meals.hasMealsBefore(from) } }
                    val profile = async { users.profile() }
                    val totals = dayTotals(meals.mealsSince(from))
                    val goal = profile.await().calorieGoal
                    val hasOlder = older.await()
                    _state.update {
                        it.copy(
                            today = today,
                            windowDays = windowDays,
                            days = totals,
                            goal = goal,
                            hasOlder = hasOlder.getOrDefault(it.hasOlder)
                        )
                    }
                }
            }.onFailure { _loadErrors.send(HistoryError("Couldn't load your history", it)) }
            _state.update { it.copy(loading = false) }
        }
    }

    companion object {
        const val WINDOW_DAYS = 30L

        fun dayTotals(meals: List<Meal>): List<DayTotal> = meals
            .groupBy { it.date }
            .mapValues { (_, day) -> day.consumedTotal() }
            .filterValues { it.mealCount > 0 }
            .map { (date, total) -> DayTotal(date, total.kcal, total.mealCount) }
            .sortedByDescending { it.date } // yyyy-MM-dd sorts correctly as text
    }
}
