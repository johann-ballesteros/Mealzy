package com.mealzy.app.ui.onboarding

import com.mealzy.app.FakeUsers
import com.mealzy.app.FakeWeights
import com.mealzy.app.MainDispatcherRule
import com.mealzy.app.collected
import java.io.IOException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class OnboardingViewModelTest {

    @get:Rule val main = MainDispatcherRule()

    private val users = FakeUsers()
    private val viewModel = OnboardingViewModel(users, FakeWeights())
    private val step get() = viewModel.state.value.step

    private fun answerUpToGoal() {
        viewModel.setGender("Male")
        viewModel.setActivityLevel("Moderately Active")
        repeat(4) { viewModel.next() }
        assertEquals(Step.GOAL, step)
    }

    @Test
    fun savesTheGoalAtTheEnd() = runTest(main.dispatcher) {
        answerUpToGoal()
        viewModel.setGoalType("Lose Weight")
        viewModel.next()
        assertEquals(Step.SUMMARY, step)
        viewModel.next()

        val (plan, name) = users.savedPlans.single()
        assertNull(name)
        assertEquals(0.5, plan.weeklySpeed, 0.0)
        assertEquals(OnboardingEvent.Saved, collected(viewModel.events).single())
    }

    @Test
    fun aMissingAnswerKeepsTheStep() = runTest(main.dispatcher) {
        val events = collected(viewModel.events)
        viewModel.next()
        answerUpToGoal()
        viewModel.next()

        assertEquals(Step.GOAL, step)
        assertEquals(
            listOf(StepProblem.GENDER, StepProblem.GOAL).map { OnboardingEvent.Invalid(it) }, events
        )
    }

    @Test
    fun aCustomPaceMustBeInRange() = runTest(main.dispatcher) {
        val events = collected(viewModel.events)
        answerUpToGoal()
        viewModel.setGoalType("Gain Weight")
        viewModel.chooseCustomPace()
        viewModel.setCustomPaceText("3")
        viewModel.next()
        assertEquals(OnboardingEvent.Invalid(StepProblem.PACE), events.single())

        viewModel.setCustomPaceText("0,35")
        viewModel.next()
        assertEquals(Step.SUMMARY, step)
        assertEquals(0.35, viewModel.state.value.plan!!.weeklySpeed, 0.0)
    }

    @Test
    fun aLowTargetNeedsConfirming() = runTest(main.dispatcher) {
        answerUpToGoal()
        viewModel.setActivityLevel("Sedentary")
        viewModel.setGoalType("Lose Weight")
        viewModel.choosePace(0.75)
        viewModel.next()
        assertEquals(Step.GOAL, step)
        assertTrue(collected(viewModel.events).single() is OnboardingEvent.ConfirmLowTarget)

        viewModel.next(confirmed = true)
        assertEquals(Step.SUMMARY, step)
    }

    @Test
    fun minorsCannotChooseWeightLoss() = runTest(main.dispatcher) {
        answerUpToGoal()
        viewModel.setAge(17)
        viewModel.setGoalType("Lose Weight")
        viewModel.next(confirmed = true)

        assertEquals(Step.GOAL, step)
        assertEquals(
            OnboardingEvent.Invalid(StepProblem.GOAL_BLOCKED), collected(viewModel.events).single()
        )
    }

    @Test
    fun aFailedSaveCanBeRetried() = runTest(main.dispatcher) {
        users.writeError = IOException("denied")
        answerUpToGoal()
        viewModel.setGoalType("Maintain Weight")
        viewModel.next()
        viewModel.next()
        assertFalse(viewModel.state.value.saving)

        users.writeError = null
        viewModel.next()
        assertEquals(1, users.savedPlans.size)
    }
}
