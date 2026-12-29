package com.mealzy.app.ui.history

import com.mealzy.app.FakeMeals
import com.mealzy.app.FakeUsers
import com.mealzy.app.FakeWeights
import com.mealzy.app.MainDispatcherRule
import com.mealzy.app.collected
import com.mealzy.app.meal
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class HistoryViewModelTest {

    @get:Rule val main = MainDispatcherRule()

    private val today = LocalDate.of(2026, 3, 10)
    private val meals = FakeMeals()
    private val weights = FakeWeights()
    private val viewModel by lazy { HistoryViewModel(meals, FakeUsers(), weights) { today } }

    @Test
    fun addsUpConsumedMealsPerDayNewestFirst() = runTest(main.dispatcher) {
        meals.all.value = listOf(
            meal("a", today.minusDays(1), 300, consumed = true),
            meal("b", today, 500, consumed = true),
            meal("c", today, 250, consumed = true),
            meal("d", today, 999) // only planned
        )
        viewModel.refresh()

        val state = viewModel.state.value
        assertEquals(
            listOf(DayTotal("2026-03-10", 750, 2), DayTotal("2026-03-09", 300, 1)), state.days
        )
        assertEquals(1800, state.goal)
        assertFalse(state.hasOlder)
        assertFalse(state.loading)
    }

    @Test
    fun loadsOlderDaysOnRequest() = runTest(main.dispatcher) {
        meals.all.value = listOf(meal("old", today.minusDays(30), 400, consumed = true))
        viewModel.refresh()
        assertEquals(emptyList<DayTotal>(), viewModel.state.value.days)
        assertTrue(viewModel.state.value.hasOlder)

        viewModel.showOlder()
        assertEquals(1, viewModel.state.value.days!!.size)
        assertFalse(viewModel.state.value.hasOlder)
    }

    @Test
    fun aFailedRefreshKeepsWhatWasLoaded() = runTest(main.dispatcher) {
        meals.all.value = listOf(meal("a", today, 500, consumed = true))
        viewModel.refresh()
        meals.readError = IOException("offline")
        viewModel.refresh()

        assertEquals(1, viewModel.state.value.days!!.size)
        assertFalse(viewModel.state.value.loading)
        assertEquals(1, collected(viewModel.loadErrors).size)
    }

    @Test
    fun theChartShowsAWeekWithGapsForDaysWithoutMeals() = runTest(main.dispatcher) {
        meals.all.value = listOf( // today is a Tuesday
            meal("a", today, 1500, consumed = true), meal("b", today.minusDays(1), 2000, consumed = true),
            meal("c", today.minusDays(2), 900, consumed = true)
        )
        viewModel.refresh()
        val state = viewModel.state.value
        assertEquals(listOf(2000, 1500, null, null, null, null, null), state.week.map { it.second?.kcal })
        assertEquals("Mar 9 – Mar 15", weekLabel(state))
        assertEquals("Average 1,750 kcal over 2 logged days", weekSummary(state))
        assertFalse(state.hasNextWeek)

        viewModel.showPreviousWeek()
        assertEquals(900, viewModel.state.value.week.last().second?.kcal)
        assertTrue(viewModel.state.value.hasNextWeek)
        viewModel.showPreviousWeek() // nothing older
        assertEquals("Mar 2 – Mar 8", weekLabel(viewModel.state.value))
        viewModel.showNextWeek()
        viewModel.showNextWeek()
        assertEquals("Mar 9 – Mar 15", weekLabel(viewModel.state.value))
    }

    @Test
    fun goingBackPastTheLoadedDaysLoadsMore() = runTest(main.dispatcher) {
        meals.all.value = listOf(meal("old", today.minusDays(33), 400, consumed = true))
        viewModel.refresh()
        repeat(5) { viewModel.showPreviousWeek() }
        assertEquals(400, viewModel.state.value.week.mapNotNull { it.second }.single().kcal)
    }

    @Test
    fun aWeekThatFailedToLoadIsNotShownAsEmptyAndLoadsLater() = runTest(main.dispatcher) {
        meals.all.value = listOf(meal("old", today.minusDays(33), 400, consumed = true))
        viewModel.refresh()
        meals.readError = IOException("offline")
        repeat(5) { viewModel.showPreviousWeek() }
        assertEquals("Couldn't load this week", weekSummary(viewModel.state.value))
        assertEquals(30L, viewModel.state.value.windowDays)

        meals.readError = null
        viewModel.refresh()
        assertEquals("400 kcal on 1 logged day", weekSummary(viewModel.state.value))
    }

    @Test
    fun weightsThatCannotLoadLeaveTheMealsAlone() = runTest(main.dispatcher) {
        weights.readError = IOException("denied")
        val errors = collected(viewModel.loadErrors)
        collected(viewModel.weights)
        viewModel.refresh()
        assertEquals("Couldn't load your weight", errors.single().what)
        assertEquals(emptyList<DayTotal>(), viewModel.state.value.days)
    }
}
