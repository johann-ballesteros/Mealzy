package com.mealzy.app.ui.weight

import com.mealzy.app.FakeUsers
import com.mealzy.app.FakeWeights
import com.mealzy.app.MainDispatcherRule
import com.mealzy.app.collected
import com.mealzy.app.data.WeightEntry
import com.mealzy.app.domain.GoalSafety
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class WeightViewModelTest {

    @get:Rule val main = MainDispatcherRule()

    private val today = LocalDate.of(2026, 3, 10)
    private val weights = FakeWeights()
    private val users = FakeUsers()
    private val viewModel by lazy { WeightViewModel(weights, users) { today } }

    @Test
    fun aNewWeightUpdatesTheProfileAndOffersAGoal() = runTest(main.dispatcher) {
        val events = collected(viewModel.events)
        viewModel.save(today, 65.0)

        assertEquals(listOf(WeightEntry(today, 65.0)), weights.all.value)
        assertEquals(65.0, users.profile.value.weightKg)
        assertEquals(1800, users.profile.value.dailyCalorieGoal) // only changes when the user agrees
        val offer = events.last() as WeightEvent.OfferGoal
        assertEquals(1800, offer.currentKcal)

        viewModel.applyGoal(offer.plan)
        assertEquals(offer.plan.targetKcal, users.profile.value.dailyCalorieGoal)
        assertEquals(WeightEvent.GoalUpdated(offer.plan.targetKcal), events.last())
    }

    @Test
    fun aGoalThatHardlyChangesIsNotOffered() = runTest(main.dispatcher) {
        val target = users.profile.value.planAt(58.0)!!.targetKcal
        users.profile.value = users.profile.value.copy(dailyCalorieGoal = target + 9)
        val events = collected(viewModel.events)
        viewModel.save(today, 58.0)
        assertEquals(listOf<WeightEvent>(WeightEvent.Saved(WeightEntry(today, 58.0))), events)
    }

    @Test
    fun aLowTargetNeedsAnExtraConfirmation() = runTest(main.dispatcher) {
        users.profile.value = users.profile.value.copy(weeklySpeed = 1.0)
        val events = collected(viewModel.events)
        viewModel.save(today, 58.0)
        val plan = (events.last() as WeightEvent.OfferGoal).plan
        viewModel.applyGoal(plan)
        assertEquals(WeightEvent.ConfirmLowTarget(plan), events.last())
        assertTrue(users.savedPlans.isEmpty())
        viewModel.applyGoal(plan, confirmed = true)
        assertEquals(1, users.savedPlans.size)
    }

    @Test
    fun aBlockedGoalIsExplainedAndNeverOffered() = runTest(main.dispatcher) {
        users.profile.value = users.profile.value.copy(age = 17)
        val events = collected(viewModel.events)
        viewModel.save(today, 65.0)
        assertEquals(WeightEvent.GoalBlocked(GoalSafety.Block.UNDER_AGE), events.last())
        assertTrue(users.savedPlans.isEmpty())
    }

    @Test
    fun anOlderEntryDoesNotBecomeTheCurrentWeight() = runTest(main.dispatcher) {
        weights.all.value = listOf(WeightEntry(today, 58.5))
        viewModel.save(today.minusDays(7), 70.0)
        assertEquals(58.5, users.profile.value.weightKg)
        assertEquals(2, weights.all.value.size)
    }

    @Test
    fun aFirstEntryForAPastDayKeepsTheWeightOfAnOlderAccount() = runTest(main.dispatcher) {
        val events = collected(viewModel.events)
        viewModel.save(today.minusDays(30), 70.0)
        assertEquals(58.5, users.profile.value.weightKg)
        assertEquals(WeightEntry(today, 58.5), weights.latest())
        assertEquals(2, weights.all.value.size)
        assertEquals(1, events.size) // saved, without a new goal
    }

    @Test
    fun deletingTheNewestEntryGoesBackToTheOneBefore() = runTest(main.dispatcher) {
        weights.all.value = listOf(WeightEntry(today, 85.0), WeightEntry(today.minusDays(7), 59.0))
        users.profile.value = users.profile.value.copy(weightKg = 85.0)
        viewModel.delete(WeightEntry(today, 85.0))
        assertEquals(59.0, users.profile.value.weightKg)
        assertEquals(1, weights.all.value.size)
    }

    @Test
    fun futureDatesAndImpossibleWeightsAreIgnored() = runTest(main.dispatcher) {
        viewModel.save(today.plusDays(1), 60.0)
        viewModel.save(today, 29.0)
        assertTrue(weights.all.value.isEmpty())
    }

    @Test
    fun aFailedSaveIsReportedAndLeavesTheProfileAlone() = runTest(main.dispatcher) {
        weights.writeError = IOException("denied")
        val events = collected(viewModel.events)
        viewModel.save(today, 65.0)
        assertTrue(events.single() is WeightEvent.Failed)
        assertEquals(58.5, users.profile.value.weightKg)
    }

    @Test
    fun describesTheChange() {
        val old = WeightEntry(LocalDate.of(2026, 3, 1), 60.0)
        assertEquals("Down 1.2 kg since Mar 1", weightChange(listOf(WeightEntry(today, 58.8), old)))
        assertEquals("Up 0.5 kg since Mar 1", weightChange(listOf(WeightEntry(today, 60.5), old)))
        assertEquals("No change since Mar 1", weightChange(listOf(WeightEntry(today, 60.0), old)))
    }
}
