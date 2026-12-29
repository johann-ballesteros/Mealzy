package com.mealzy.app.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mealzy.app.data.AuthRepository
import com.mealzy.app.data.UserProfile
import com.mealzy.app.data.UserRepository
import com.mealzy.app.data.WrongPasswordException
import com.mealzy.app.ui.auth.PASSWORD_MIN_LENGTH
import com.mealzy.app.ui.common.attempt
import com.mealzy.app.ui.common.orNullOnError
import com.mealzy.app.ui.common.whileVisible
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface PasswordState {
    data object Idle : PasswordState
    data object Saving : PasswordState
    data object Changed : PasswordState
    data class Problem(val reason: PasswordProblem, val cause: Throwable? = null) : PasswordState
}

enum class PasswordProblem { CURRENT_MISSING, TOO_SHORT, SAME_AS_CURRENT, MISMATCH, WRONG_CURRENT, FAILED }

sealed interface DeletionState {
    data object Idle : DeletionState
    data object Deleting : DeletionState
    data object Deleted : DeletionState

    /** [cause] is null when the password field was empty. */
    data class Failed(val cause: Throwable?) : DeletionState
}

class ProfileViewModel(
    private val auth: AuthRepository,
    private val users: UserRepository
) : ViewModel() {

    private val _loadErrors = Channel<Throwable>(Channel.BUFFERED)
    val loadErrors = _loadErrors.receiveAsFlow()

    val email: String get() = auth.email.orEmpty()

    /** Null until loaded. */
    val profile: StateFlow<UserProfile?> = users.observeProfile()
        .orNullOnError { _loadErrors.send(it) }
        .stateIn(viewModelScope, whileVisible, null)

    private val _password = MutableStateFlow<PasswordState>(PasswordState.Idle)
    val password = _password.asStateFlow()

    /** Call when the change-password dialog opens. */
    fun resetPasswordState() {
        if (_password.value != PasswordState.Saving) _password.value = PasswordState.Idle
    }

    fun changePassword(current: String, new: String, confirm: String) {
        if (_password.value == PasswordState.Saving) return
        val problem = when {
            current.isEmpty() -> PasswordProblem.CURRENT_MISSING
            new.length < PASSWORD_MIN_LENGTH -> PasswordProblem.TOO_SHORT
            new == current -> PasswordProblem.SAME_AS_CURRENT
            new != confirm -> PasswordProblem.MISMATCH
            else -> null
        }
        if (problem != null) {
            _password.value = PasswordState.Problem(problem)
            return
        }
        _password.value = PasswordState.Saving
        viewModelScope.launch {
            _password.value = attempt { auth.changePassword(current, new) }.fold(
                onSuccess = { PasswordState.Changed },
                onFailure = {
                    if (it is WrongPasswordException) PasswordState.Problem(PasswordProblem.WRONG_CURRENT)
                    else PasswordState.Problem(PasswordProblem.FAILED, it)
                }
            )
        }
    }

    private val _deletion = MutableStateFlow<DeletionState>(DeletionState.Idle)
    val deletion = _deletion.asStateFlow()

    /** Call when the delete-account dialog closes. */
    fun clearDeletion() {
        if (_deletion.value is DeletionState.Failed) _deletion.value = DeletionState.Idle
    }

    /** Removes everything stored about the user, then the account itself. */
    fun deleteAccount(password: String) {
        if (_deletion.value == DeletionState.Deleting) return
        if (password.isEmpty()) {
            _deletion.value = DeletionState.Failed(null)
            return
        }
        _deletion.value = DeletionState.Deleting
        viewModelScope.launch {
            // Leaving the screen must not stop this halfway.
            withContext(NonCancellable) {
                _deletion.value = attempt {
                    auth.confirmPassword(password)
                    users.deleteAllData()
                    auth.deleteAccount()
                }.fold({ DeletionState.Deleted }, { DeletionState.Failed(it) })
            }
        }
    }

    fun signOut() = auth.signOut()
}
