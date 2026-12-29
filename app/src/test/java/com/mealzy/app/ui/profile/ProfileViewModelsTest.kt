package com.mealzy.app.ui.profile

import androidx.lifecycle.viewModelScope
import com.mealzy.app.FakeAuth
import com.mealzy.app.FakeUsers
import com.mealzy.app.FakeWeights
import com.mealzy.app.MainDispatcherRule
import com.mealzy.app.collected
import com.mealzy.app.data.WeightEntry
import com.mealzy.app.data.WrongPasswordException
import com.mealzy.app.domain.GoalSafety
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ProfileViewModelsTest {

    @get:Rule val main = MainDispatcherRule()

    private val users = FakeUsers()
    private val auth = FakeAuth()
    private val weights = FakeWeights()
    private val today = LocalDate.of(2026, 3, 10)

    private val form = ProfileForm(
        name = " Ana ", gender = "Female", age = 24, heightCm = 162.0, weightKg = 58.5,
        activityLevel = "Moderately Active", goalType = "Lose Weight", pace = 0.25
    )

    @Test
    fun savesTheRecalculatedGoal() = runTest(main.dispatcher) {
        val viewModel = EditProfileViewModel(users, weights) { today }
        viewModel.save(form)

        val (plan, name) = users.savedPlans.single()
        assertEquals("Ana", name)
        assertEquals(EditProfileEvent.Saved(plan.targetKcal), collected(viewModel.events).single())
    }

    @Test
    fun aChangedWeightIsAddedToTheLog() = runTest(main.dispatcher) {
        EditProfileViewModel(users, weights) { today }.save(form)
        assertTrue(weights.all.value.isEmpty())
        EditProfileViewModel(users, weights) { today }.save(form.copy(weightKg = 57.0))
        assertEquals(listOf(WeightEntry(today, 57.0)), weights.all.value)
    }

    @Test
    fun aLowTargetIsOnlySavedAfterConfirming() = runTest(main.dispatcher) {
        val viewModel = EditProfileViewModel(users, weights) { today }
        val events = collected(viewModel.events)
        viewModel.save(form.copy(pace = 1.0))
        assertTrue(users.savedPlans.isEmpty())

        val confirm = events.single() as EditProfileEvent.ConfirmLowTarget
        viewModel.save(confirm.form, confirmed = true)
        assertEquals(1, users.savedPlans.size)
    }

    @Test
    fun aBlockedGoalIsNeverSavedEvenWhenConfirmed() = runTest(main.dispatcher) {
        val viewModel = EditProfileViewModel(users, weights) { today }
        viewModel.save(form.copy(age = 17), confirmed = true)

        assertTrue(users.savedPlans.isEmpty())
        assertEquals(
            EditProfileEvent.Blocked(GoalSafety.Block.UNDER_AGE), collected(viewModel.events).single()
        )
    }

    @Test
    fun explainsWhichFieldIsWrong() = runTest(main.dispatcher) {
        val viewModel = EditProfileViewModel(users, weights) { today }
        val events = collected(viewModel.events)
        viewModel.save(form.copy(name = " "))
        viewModel.save(form.copy(weightKg = null))
        viewModel.save(form.copy(age = 9))
        viewModel.save(form.copy(weightKg = 251.0))
        viewModel.save(form.copy(heightCm = 99.0))
        viewModel.save(form.copy(pace = null))

        assertEquals(ProfileProblem.entries.map { EditProfileEvent.Invalid(it) }, events)
    }

    @Test
    fun nothingCanBeSavedWhenTheProfileDidNotLoad() = runTest(main.dispatcher) {
        users.readError = IOException("offline")
        val viewModel = EditProfileViewModel(users, weights) { today }
        viewModel.save(form)

        assertFalse(viewModel.state.value.canSave)
        assertTrue(users.savedPlans.isEmpty())
    }

    @Test
    fun changesThePasswordOnlyWithTheRightCurrentOne() {
        val viewModel = ProfileViewModel(auth, users)
        fun change(current: String, new: String, confirm: String = new): PasswordState {
            viewModel.changePassword(current, new, confirm)
            return viewModel.password.value
        }
        assertEquals(PasswordState.Problem(PasswordProblem.CURRENT_MISSING), change("", "newpass"))
        assertEquals(PasswordState.Problem(PasswordProblem.TOO_SHORT), change("secret1", "123"))
        assertEquals(PasswordState.Problem(PasswordProblem.SAME_AS_CURRENT), change("secret1", "secret1"))
        assertEquals(PasswordState.Problem(PasswordProblem.MISMATCH), change("secret1", "newpass", "other"))
        assertEquals(PasswordState.Problem(PasswordProblem.WRONG_CURRENT), change("wrong", "newpass"))
        assertEquals("secret1", auth.password)
        assertEquals(PasswordState.Changed, change("secret1", "newpass"))
        assertEquals("newpass", auth.password)
    }

    @Test
    fun deletingTheAccountNeedsThePasswordAndRemovesTheDataFirst() {
        val viewModel = ProfileViewModel(auth, users)
        viewModel.deleteAccount("")
        assertEquals(DeletionState.Failed(null), viewModel.deletion.value)
        viewModel.deleteAccount("wrong")
        assertTrue((viewModel.deletion.value as DeletionState.Failed).cause is WrongPasswordException)
        assertFalse(users.dataDeleted)

        users.writeError = IOException("offline")
        viewModel.deleteAccount("secret1")
        assertTrue(viewModel.deletion.value is DeletionState.Failed)
        assertFalse(auth.deleted) // the account stays while data is left

        users.writeError = null
        viewModel.deleteAccount("secret1")
        assertEquals(DeletionState.Deleted, viewModel.deletion.value)
        assertTrue(users.dataDeleted && auth.deleted)
    }

    @Test
    fun leavingTheScreenDoesNotStopADeletionHalfway() = runTest(main.dispatcher) {
        val auth = FakeAuth()
        val users = FakeUsers()
        val pending = CompletableDeferred<Unit>()
        users.beforeDelete = { pending.await() }
        val viewModel = ProfileViewModel(auth, users)
        viewModel.deleteAccount("secret1")
        viewModel.viewModelScope.cancel()
        pending.complete(Unit)
        assertTrue(users.dataDeleted)
        assertTrue(auth.deleted)
    }
}
