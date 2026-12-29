package com.mealzy.app.ui.planner

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mealzy.app.data.FoodItem
import com.mealzy.app.data.LocalFoods
import com.mealzy.app.data.Meal
import com.mealzy.app.data.MealRepository
import com.mealzy.app.data.MealStatus
import com.mealzy.app.data.MealTypes
import com.mealzy.app.data.OnlineFoodSource
import com.mealzy.app.domain.Macros
import com.mealzy.app.domain.MealLimits
import com.mealzy.app.ui.common.attempt
import com.mealzy.app.ui.common.orNullOnError
import com.mealzy.app.ui.common.whileVisible
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PlannerUiState(
    val date: LocalDate,
    val today: LocalDate,
    val mealType: String,
    val query: String = "",
    /** Local foods matching [query], shown a page at a time. */
    val foods: List<FoodItem> = emptyList(),
    val hasMoreFoods: Boolean = false,
    val suggestions: List<Suggestion> = emptyList(),
    /** The search for [query] is over and found nothing, here or online. */
    val noMatches: Boolean = false
)

data class DayMeals(val date: LocalDate, val meals: List<Meal>)

sealed interface PlannerEvent {
    data class Planned(val name: String, val mealType: String) : PlannerEvent
    data class Updated(val mealId: String) : PlannerEvent
    data object Deleted : PlannerEvent
    data class PlanFailed(val cause: Throwable) : PlannerEvent
    data class UpdateFailed(val mealId: String, val cause: Throwable) : PlannerEvent
    data class DeleteFailed(val cause: Throwable) : PlannerEvent
    data class LoadFailed(val cause: Throwable) : PlannerEvent
}

@OptIn(ExperimentalCoroutinesApi::class)
class PlannerViewModel(
    private val meals: MealRepository,
    private val onlineFoods: OnlineFoodSource,
    private val isOnline: () -> Boolean,
    initialDate: LocalDate? = null,
    initialType: String? = null,
    private val now: () -> LocalDate = LocalDate::now
) : ViewModel() {

    private var foodLimit = FOOD_PAGE
    private var suggestJob: Job? = null
    private var saving = false // blocks a second save while one is still in flight

    private val _state = MutableStateFlow(
        PlannerUiState(
            date = initialDate ?: now(),
            today = now(),
            mealType = initialType?.takeIf { it in MealTypes.ALL } ?: MealTypes.BREAKFAST
        ).withFoods("")
    )
    val state = _state.asStateFlow()

    private val _events = Channel<PlannerEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    /** The chosen date with its planned and consumed meals. Null until loaded. */
    val dayMeals: StateFlow<DayMeals?> = _state
        .map { it.date }
        .distinctUntilChanged()
        .flatMapLatest { day ->
            meals.observeDay(day).map { DayMeals(day, it) }.orNullOnError { _events.send(PlannerEvent.LoadFailed(it)) }
        }
        .stateIn(viewModelScope, whileVisible, null)

    // ---------- Date and meal type ----------

    fun selectDate(newDate: LocalDate) = _state.update { it.copy(date = newDate, today = now()) }

    fun moveDays(days: Long) = selectDate(_state.value.date.plusDays(days))

    fun refreshToday() = _state.update { it.copy(today = now()) }

    fun selectType(type: String) = _state.update { it.copy(mealType = type) }

    // ---------- Food search ----------

    /** Local foods right away; USDA foods after a short pause in typing. */
    fun search(text: String) {
        val query = text.trim()
        if (query == _state.value.query) return
        suggestJob?.cancel()
        foodLimit = FOOD_PAGE

        val local = if (query.length < 2) emptyList()
        else LocalFoods.search(query).take(4).map { Suggestion(it, online = false) }
        // Online suggestions are optional: skipped without a message when offline or on an error.
        val searchOnline = query.length >= 3 && isOnline()
        _state.update {
            val next = it.withFoods(query).copy(suggestions = local)
            next.copy(noMatches = query.length >= 2 && next.foods.isEmpty() && !searchOnline)
        }
        if (!searchOnline) return
        suggestJob = viewModelScope.launch {
            delay(TYPING_PAUSE_MS)
            val found = attempt { onlineFoods.search(query, limit = 6) }.getOrDefault(emptyList())
            _state.update { state ->
                state.copy(
                    suggestions = local + found.take(5).map { Suggestion(it, online = true) },
                    noMatches = state.foods.isEmpty() && found.isEmpty()
                )
            }
        }
    }

    fun hideSuggestions() {
        suggestJob?.cancel()
        _state.update { it.copy(suggestions = emptyList()) }
    }

    fun showMoreFoods() {
        foodLimit += FOOD_PAGE
        _state.update { it.withFoods(it.query) }
    }

    private fun PlannerUiState.withFoods(query: String): PlannerUiState {
        val found = LocalFoods.search(query)
        return copy(query = query, foods = found.take(foodLimit), hasMoreFoods = found.size > foodLimit)
    }

    // ---------- Changing meals ----------

    fun plan(name: String, kcal: Int, macros: Macros? = null) {
        if (saving) return
        saving = true
        val meal = Meal(
            date = _state.value.date.toString(),
            mealType = _state.value.mealType,
            name = name.take(MealLimits.NAME_LENGTH),
            kcal = kcal,
            status = MealStatus.PLANNED,
            macros = macros
        )
        viewModelScope.launch {
            val result = attempt { meals.add(meal) }
            saving = false
            _events.send(
                result.fold({ PlannerEvent.Planned(name, meal.mealType) }, { PlannerEvent.PlanFailed(it) })
            )
        }
    }

    fun update(meal: Meal, name: String, kcal: Int, mealType: String) {
        viewModelScope.launch {
            val result = attempt {
                meals.update(
                    meal.id, name.trim().take(MealLimits.NAME_LENGTH), kcal, mealType,
                    macros = meal.macrosFor(kcal)
                )
            }
            _events.send(
                result.fold({ PlannerEvent.Updated(meal.id) }, { PlannerEvent.UpdateFailed(meal.id, it) })
            )
        }
    }

    fun delete(meal: Meal) {
        viewModelScope.launch {
            val result = attempt { meals.delete(meal.id) }
            _events.send(result.fold({ PlannerEvent.Deleted }, { PlannerEvent.DeleteFailed(it) }))
        }
    }

    private companion object {
        const val FOOD_PAGE = 6
        const val TYPING_PAUSE_MS = 400L
    }
}
