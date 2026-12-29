package com.mealzy.app.ui.home

import com.mealzy.app.FakeMeals
import com.mealzy.app.FakeUsers
import com.mealzy.app.MainDispatcherRule
import com.mealzy.app.collected
import com.mealzy.app.meal
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class HomeViewModelTest {

    @get:Rule val main = MainDispatcherRule()

    private var today = LocalDate.of(2026, 3, 10)
    private val meals = FakeMeals()
    private val users = FakeUsers()
    private val viewModel by lazy { HomeViewModel(meals, users, now = { today }) }

    @Test
    fun onlyConsumedMealsCountTowardTheGoal() = runTest(main.dispatcher) {
        meals.all.value = listOf(meal("a", today, 600, consumed = true), meal("b", today, 900))
        collected(viewModel.state)

        val day = viewModel.state.value.day!!
        assertEquals("Ana", day.firstName)
        assertEquals(600, day.consumedKcal)
        assertEquals(1200, day.remainingKcal)
        assertEquals(33, day.percentOfGoal)
        assertEquals(1, day.consumedCount)
    }

    @Test
    fun consumingAMealUpdatesTheTotals() = runTest(main.dispatcher) {
        val planned = meal("a", today, 500)
        meals.all.value = listOf(planned)
        collected(viewModel.state)
        val events = collected(viewModel.events)

        viewModel.consume(planned)

        assertEquals(500, viewModel.state.value.day!!.consumedKcal)
        assertEquals(listOf(HomeEvent.Consumed("Adobo")), events)
    }

    @Test
    fun mealsOfOtherDaysCannotBeConsumed() = runTest(main.dispatcher) {
        val tomorrow = meal("a", today.plusDays(1), 500)
        meals.all.value = listOf(tomorrow)
        collected(viewModel.state)

        viewModel.moveDays(1)
        assertFalse(viewModel.state.value.canConsume)
        viewModel.consume(tomorrow)
        assertEquals(0, viewModel.state.value.day!!.consumedKcal)

        today = today.plusDays(1) // midnight passes while the app is open
        viewModel.refreshToday()
        assertTrue(viewModel.state.value.canConsume)
    }

    @Test
    fun aProfileThatCannotLoadIsReportedInsteadOfShowingADefaultGoal() = runTest(main.dispatcher) {
        users.readError = IOException("offline")
        collected(viewModel.state)

        assertNull(viewModel.state.value.day)
        assertEquals("profile", (collected(viewModel.events).single() as HomeEvent.LoadFailed).what)
    }
}
