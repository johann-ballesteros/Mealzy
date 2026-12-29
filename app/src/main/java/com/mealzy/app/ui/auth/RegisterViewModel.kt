package com.mealzy.app.ui.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mealzy.app.data.AuthRepository
import com.mealzy.app.data.UserRepository
import com.mealzy.app.domain.ProfileLimits
import com.mealzy.app.ui.common.attempt
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

const val PASSWORD_MIN_LENGTH = 6

data class RegisterForm(
    val fullName: String,
    val email: String,
    val username: String,
    val password: String,
    val confirmPassword: String,
    val termsAccepted: Boolean
)

enum class RegisterProblem { MISSING_FIELDS, BAD_EMAIL, PASSWORD_MISMATCH, PASSWORD_TOO_SHORT, TERMS }

sealed interface RegisterEvent {
    data class Invalid(val problem: RegisterProblem) : RegisterEvent
    data object Registered : RegisterEvent
    data class AccountFailed(val cause: Throwable) : RegisterEvent
    data class ProfileFailed(val cause: Throwable) : RegisterEvent
}

class RegisterViewModel(
    private val auth: AuthRepository,
    private val users: UserRepository,
    private val isEmail: (String) -> Boolean
) : ViewModel() {

    private val _busy = MutableStateFlow(false)
    val busy = _busy.asStateFlow()

    private val _events = Channel<RegisterEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    fun register(input: RegisterForm) {
        if (_busy.value) return
        val form = input.copy(
            fullName = input.fullName.trim().take(ProfileLimits.NAME_LENGTH),
            email = input.email.trim(),
            username = input.username.trim().take(ProfileLimits.NAME_LENGTH)
        )
        problemWith(form)?.let {
            _events.trySend(RegisterEvent.Invalid(it))
            return
        }
        _busy.value = true
        viewModelScope.launch {
            // Closing the screen halfway must not leave an account without a profile.
            val outcome = withContext(NonCancellable) { createAccount(form) }
            if (outcome != RegisterEvent.Registered) _busy.value = false
            _events.send(outcome)
        }
    }

    private suspend fun createAccount(form: RegisterForm): RegisterEvent {
        attempt { auth.register(form.email, form.password) }
            .onFailure { return RegisterEvent.AccountFailed(it) }
        attempt { users.create(form.fullName, form.email, form.username) }
            .onFailure {
                attempt { auth.undoRegistration() }
                return RegisterEvent.ProfileFailed(it)
            }
        return RegisterEvent.Registered
    }

    private fun problemWith(form: RegisterForm): RegisterProblem? = when {
        listOf(form.fullName, form.email, form.username, form.password, form.confirmPassword)
            .any { it.isEmpty() } -> RegisterProblem.MISSING_FIELDS
        !isEmail(form.email) -> RegisterProblem.BAD_EMAIL
        form.password != form.confirmPassword -> RegisterProblem.PASSWORD_MISMATCH
        form.password.length < PASSWORD_MIN_LENGTH -> RegisterProblem.PASSWORD_TOO_SHORT
        !form.termsAccepted -> RegisterProblem.TERMS
        else -> null
    }
}
