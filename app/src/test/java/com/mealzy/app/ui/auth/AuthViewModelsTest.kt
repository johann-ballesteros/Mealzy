package com.mealzy.app.ui.auth

import com.mealzy.app.FakeAuth
import com.mealzy.app.FakeUsers
import com.mealzy.app.MainDispatcherRule
import com.mealzy.app.collected
import java.io.IOException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class AuthViewModelsTest {

    @get:Rule val main = MainDispatcherRule()

    private val auth = FakeAuth().apply { signOut() }
    private val users = FakeUsers()
    private val login = LoginViewModel(auth) { "@" in it }
    private val register = RegisterViewModel(auth, users) { "@" in it }

    private val form = RegisterForm(" Ana Reyes ", "ana@example.com", "ana", "secret1", "secret1", true)

    @Test
    fun loginSignsInAndStaysBusyUntilTheNextScreen() = runTest(main.dispatcher) {
        val events = collected(login.events)
        login.signIn("", "x")
        login.signIn(" ana@example.com ", "secret1")

        assertEquals(listOf(LoginEvent.MissingFields, LoginEvent.Success), events)
        assertTrue(auth.isSignedIn)
        assertTrue(login.busy.value)
    }

    @Test
    fun aFailedLoginCanBeRetried() = runTest(main.dispatcher) {
        auth.error = IOException("no internet")
        login.signIn("ana@example.com", "secret1")

        assertTrue(collected(login.events).single() is LoginEvent.Failed)
        assertFalse(login.busy.value)
    }

    @Test
    fun sendsAPasswordResetToAValidEmail() = runTest(main.dispatcher) {
        login.resetPassword("ana")
        assertEquals(ResetState.BadEmail, login.reset.value)
        login.resetPassword(" ana@example.com ")
        assertEquals(ResetState.Sent, login.reset.value)
        assertEquals(listOf("ana@example.com"), auth.resetEmails)

        auth.error = IOException("no internet")
        login.resetPassword("ana@example.com")
        assertTrue(login.reset.value is ResetState.Failed)
        login.clearReset()
        assertEquals(ResetState.Idle, login.reset.value)
    }

    @Test
    fun registeringCreatesTheProfile() = runTest(main.dispatcher) {
        register.register(form)
        assertEquals(listOf<RegisterEvent>(RegisterEvent.Registered), collected(register.events))
        assertEquals(listOf("Ana Reyes"), users.created)
    }

    @Test
    fun anAccountWithoutAProfileIsRemovedAgain() = runTest(main.dispatcher) {
        users.writeError = IOException("denied")
        register.register(form)

        assertTrue(collected(register.events).single() is RegisterEvent.ProfileFailed)
        assertTrue(auth.registrationUndone)
        assertFalse(register.busy.value)
    }

    @Test
    fun checksTheFormBeforeCreatingAnAccount() = runTest(main.dispatcher) {
        val events = collected(register.events)
        register.register(form.copy(username = "  "))
        register.register(form.copy(email = "ana"))
        register.register(form.copy(confirmPassword = "other"))
        register.register(form.copy(password = "12345", confirmPassword = "12345"))
        register.register(form.copy(termsAccepted = false))

        assertEquals(RegisterProblem.entries.map { RegisterEvent.Invalid(it) }, events)
        assertFalse(auth.isSignedIn)
    }
}
