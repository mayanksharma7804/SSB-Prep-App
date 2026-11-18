package com.ssbprep.feature.auth

import android.content.Context
import android.util.Patterns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ssbprep.core.data.auth.AuthException
import com.ssbprep.core.data.auth.AuthRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AuthUiState(
    val isSignUp: Boolean = false,
    val name: String = "",
    val email: String = "",
    val password: String = "",
    val confirm: String = "",
    val nameError: String? = null,
    val emailError: String? = null,
    val passwordError: String? = null,
    val confirmError: String? = null,
    val loading: Boolean = false,
    val googleLoading: Boolean = false,
    val message: String? = null,
    val info: String? = null,
)

@HiltViewModel
class AuthViewModel @Inject constructor(private val auth: AuthRepository) : ViewModel() {

    private val _state = MutableStateFlow(AuthUiState())
    val state: StateFlow<AuthUiState> = _state

    fun toggleMode() = _state.update { AuthUiState(isSignUp = !it.isSignUp, email = it.email) }
    fun onName(v: String) = _state.update { it.copy(name = v, nameError = null) }
    fun onEmail(v: String) = _state.update { it.copy(email = v, emailError = null) }
    fun onPassword(v: String) = _state.update { it.copy(password = v, passwordError = null) }
    fun onConfirm(v: String) = _state.update { it.copy(confirm = v, confirmError = null) }
    fun consumeMessage() = _state.update { it.copy(message = null, info = null) }

    fun submit() {
        val s = _state.value
        val emailOk = Patterns.EMAIL_ADDRESS.matcher(s.email.trim()).matches()
        var next = s.copy(
            emailError = if (!emailOk) "Enter a valid email" else null,
            passwordError = when {
                s.password.isEmpty() -> "Enter your password"
                s.isSignUp && !strong(s.password) -> "At least 8 characters with a letter and a number"
                else -> null
            },
        )
        if (s.isSignUp) {
            next = next.copy(
                nameError = if (s.name.trim().length < 2) "Enter your full name" else null,
                confirmError = if (s.confirm != s.password) "Passwords don't match" else null,
            )
        }
        _state.value = next
        if (listOf(next.nameError, next.emailError, next.passwordError, next.confirmError).any { it != null }) return

        viewModelScope.launch {
            _state.update { it.copy(loading = true) }
            try {
                if (s.isSignUp) auth.signUp(s.name, s.email, s.password) else auth.signIn(s.email, s.password)
                // Navigation happens automatically via the auth state.
            } catch (e: AuthException) {
                _state.update { it.copy(message = e.message) }
            } finally {
                _state.update { it.copy(loading = false) }
            }
        }
    }

    fun google(activityContext: Context) {
        viewModelScope.launch {
            _state.update { it.copy(googleLoading = true) }
            try {
                auth.signInWithGoogle(activityContext)
            } catch (e: AuthException) {
                _state.update { it.copy(message = e.message) }
            } finally {
                _state.update { it.copy(googleLoading = false) }
            }
        }
    }

    fun resetPassword(email: String, onDone: () -> Unit) {
        if (!Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches()) {
            _state.update { it.copy(message = "Enter a valid email") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(loading = true) }
            try {
                auth.sendPasswordReset(email)
                // Same message whether or not the account exists (no account enumeration).
                _state.update { it.copy(info = "If an account exists for $email, a reset link is on its way.") }
                onDone()
            } catch (e: AuthException) {
                _state.update { it.copy(message = e.message) }
            } finally {
                _state.update { it.copy(loading = false) }
            }
        }
    }

    private fun strong(p: String) = p.length >= 8 && p.any { it.isLetter() } && p.any { it.isDigit() }
}
