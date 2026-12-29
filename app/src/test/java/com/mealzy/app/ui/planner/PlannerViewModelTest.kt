package com.mealzy.app.ui.planner

import com.mealzy.app.FakeMeals
import com.mealzy.app.FakeOnlineFoods
import com.mealzy.app.MainDispatcherRule
import com.mealzy.app.collected
import com.mealzy.app.data.FoodItem
import com.mealzy.app.meal
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PlannerViewModelTest {

    @get:Rule val main = MainDispatcherRule()

    private val today = LocalDate.of(2026, 3, 10)
    private val meals = FakeMeals()
    private val usda = FakeOnlineFoods().apply { results = listOf(FoodItem("Rice, brown", 112)) }
    private var online = true
    private val viewModel by lazy { PlannerViewModel(meals, usda, { online }, initialType = "Dinner") { today } }

    @Test
    fun plansAMealForTheChosenDateAndType() = runTest(main.dispatcher) {
        val shown = collected(viewModel.dayMeals)
        viewModel.moveDays(1)
        viewModel.plan("Sinigang", 320)

        val saved = shown.last()!!.meals.single()
        assertEquals("2026-03-11", saved.date)
        assertEquals("Dinner", saved.mealType)
        assertFalse(saved.isConsumed)
        assertEquals(PlannerEvent.Planned("Sinigang", "Dinner"), collected(viewModel.events).single())
    }

    @Test
    fun aFailedSaveDoesNotBlockTheNextOne() = runTest(main.dispatcher) {
        meals.writeError = IOException("denied")
        viewModel.plan("Sinigang", 320)
        meals.writeError = null
        viewModel.plan("Sinigang", 320)
        assertEquals(1, meals.all.value.size)
    }

    @Test
    fun editsAndDeletesMeals() = runTest(main.dispatcher) {
        val first = meal("a", today, 300)
        meals.all.value = listOf(first)
        viewModel.update(first, " Adobo flakes ", 450, "Breakfast")
        assertEquals(first.copy(name = "Adobo flakes", kcal = 450, mealType = "Breakfast"), meals.all.value.single())

        viewModel.delete(first)
        assertTrue(meals.all.value.isEmpty())
    }

    @Test
    fun suggestsLocalFoodsAtOnceAndUsdaFoodsAfterAPause() = runTest(main.dispatcher) {
        viewModel.search("ric")
        viewModel.search("rice")
        assertTrue(viewModel.state.value.suggestions.isNotEmpty())
        assertTrue(viewModel.state.value.suggestions.none { it.online })

        advanceTimeBy(401)
        assertEquals(listOf("rice"), usda.queries) // only the last text is looked up
        assertEquals("Rice, brown", viewModel.state.value.suggestions.last().food.name)
    }

    @Test
    fun saysNoMatchesOnlyAfterTheOnlineSearchFoundNothing() = runTest(main.dispatcher) {
        viewModel.search("zzzz")
        assertFalse(viewModel.state.value.noMatches) // still searching
        advanceTimeBy(401)
        assertFalse(viewModel.state.value.noMatches) // found online
        viewModel.hideSuggestions() // after choosing one
        assertFalse(viewModel.state.value.noMatches)

        usda.results = emptyList()
        viewModel.search("zzzzz")
        advanceTimeBy(401)
        assertTrue(viewModel.state.value.noMatches)
        viewModel.search("rice")
        assertFalse(viewModel.state.value.noMatches)
        online = false
        viewModel.search("zzzz")
        assertTrue(viewModel.state.value.noMatches)
    }

    @Test
    fun hiddenSuggestionsStayHidden() = runTest(main.dispatcher) {
        viewModel.search("rice")
        viewModel.hideSuggestions()
        advanceUntilIdle()
        assertTrue(viewModel.state.value.suggestions.isEmpty())
        assertTrue(usda.queries.isEmpty())
    }

    @Test
    fun searchWorksOfflineWithLocalFoods() = runTest(main.dispatcher) {
        online = false
        viewModel.search("rice")
        advanceUntilIdle()
        assertTrue(usda.queries.isEmpty())
        assertTrue(viewModel.state.value.foods.isNotEmpty())
    }

    @Test
    fun showsLocalFoodsAPageAtATime() {
        assertEquals(6, viewModel.state.value.foods.size)
        assertTrue(viewModel.state.value.hasMoreFoods)
        viewModel.showMoreFoods()
        assertEquals(12, viewModel.state.value.foods.size)
    }
}
