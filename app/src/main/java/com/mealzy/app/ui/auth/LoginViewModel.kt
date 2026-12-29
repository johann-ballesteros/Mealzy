package com.mealzy.app.ui.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mealzy.app.data.AuthRepository
import com.mealzy.app.ui.common.attempt
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

sealed interface LoginEvent {
    data object MissingFields : LoginEvent
    data object Success : LoginEvent
    data class Failed(val cause: Throwable) : LoginEvent
}

sealed interface ResetState {
    data object Idle : ResetState
    data object Sending : ResetState
    data object Sent : ResetState
    data object BadEmail : ResetState
    data class Failed(val cause: Throwable) : ResetState
}

class LoginViewModel(
    private val auth: AuthRepository,
    private val isEmail: (String) -> Boolean
) : ViewModel() {

    private val _busy = MutableStateFlow(false)
    val busy = _busy.asStateFlow()

    private val _events = Channel<LoginEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    val signedIn: Flow<Boolean> = auth.signedIn

    private val _reset = MutableStateFlow<ResetState>(ResetState.Idle)
    val reset = _reset.asStateFlow()

    /** Call when the reset dialog closes. */
    fun clearReset() {
        if (_reset.value != ResetState.Sending) _reset.value = ResetState.Idle
    }

    fun resetPassword(email: String) {
        if (_reset.value == ResetState.Sending) return
        if (!isEmail(email.trim())) {
            _reset.value = ResetState.BadEmail
            return
        }
        _reset.value = ResetState.Sending
        viewModelScope.launch {
            _reset.value = attempt { auth.sendPasswordReset(email.trim()) }
                .fold({ ResetState.Sent }, { ResetState.Failed(it) })
        }
    }

    fun signIn(email: String, password: String) {
        if (_busy.value) return
        if (email.isBlank() || password.isEmpty()) {
            _events.trySend(LoginEvent.MissingFields)
            return
        }
        _busy.value = true
        viewModelScope.launch {
            attempt { auth.signIn(email.trim(), password) }
                .onSuccess { _events.send(LoginEvent.Success) } // stays busy until the next screen opens
                .onFailure {
                    _busy.value = false
                    _events.send(LoginEvent.Failed(it))
                }
        }
    }
}
