package st.ppvs.android.ui.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import st.ppvs.android.data.repo.AuthRepository
import st.ppvs.android.domain.OAuthProvider
import javax.inject.Inject

/** The five auth screens the site exposes (`/auth/{login,register,recover,verify}`). */
enum class AuthMode { LOGIN, REGISTER, RECOVER, VERIFY }

data class AuthUiState(
    val mode: AuthMode = AuthMode.LOGIN,
    // login
    val login: String = "",
    val password: String = "",
    // register
    val username: String = "",
    val email: String = "",
    val password1: String = "",
    val password2: String = "",
    // recover / verify completion
    val code: String = "",
    val busy: Boolean = false,
    /** Success message (register confirmation, "reset link sent", …). */
    val message: String? = null,
    val error: String? = null,
    /** True after a successful login — the screen pops itself. */
    val done: Boolean = false,
) {
    val canLogin: Boolean get() = login.isNotBlank() && password.length >= 8
    val canRegister: Boolean
        get() = username.isNotBlank() && email.isNotBlank() &&
            password1.length >= 8 && password1 == password2
    val canRecover: Boolean get() = email.isNotBlank()
    val canReset: Boolean get() = code.isNotBlank() && password1.length >= 8
    val canVerifyCode: Boolean get() = code.isNotBlank()
}

/**
 * Auth screen state machine (Phase 7). Turnstile is orchestrated by the
 * screen (it needs the FragmentManager); this VM owns the forms and the
 * repository calls. OAuth start URLs come from [startOAuth] — the screen
 * opens them in a Custom Tab; the callback is handled app-level by
 * MainActivity (see [st.ppvs.android.MainActivity]).
 */
@HiltViewModel
class AuthViewModel @Inject constructor(
    private val authRepository: AuthRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AuthUiState())
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    fun setMode(mode: AuthMode) = _uiState.update {
        it.copy(mode = mode, error = null, message = null)
    }

    /** Surface a client-side failure (e.g. a Turnstile refusal). */
    fun fail(message: String) = _uiState.update { it.copy(error = message, busy = false) }

    fun onLoginChange(value: String) = _uiState.update { it.copy(login = value, error = null) }
    fun onPasswordChange(value: String) = _uiState.update { it.copy(password = value, error = null) }
    fun onUsernameChange(value: String) = _uiState.update { it.copy(username = value, error = null) }
    fun onEmailChange(value: String) = _uiState.update { it.copy(email = value, error = null) }
    fun onPassword1Change(value: String) = _uiState.update { it.copy(password1 = value, error = null) }
    fun onPassword2Change(value: String) = _uiState.update { it.copy(password2 = value, error = null) }
    fun onCodeChange(value: String) = _uiState.update { it.copy(code = value, error = null) }

    fun login() {
        val state = _uiState.value
        if (!state.canLogin) return
        launch(repository = { authRepository.login(state.login, state.password) }, success = true)
    }

    /** [turnstileToken] comes from the challenge sheet (register/recover/verify). */
    fun register(turnstileToken: String) {
        val state = _uiState.value
        if (!state.canRegister) return
        launch(
            repository = {
                authRepository.register(
                    state.username, state.email, state.password1, state.password2, turnstileToken,
                )
            },
            success = false,
        )
    }

    fun recover(turnstileToken: String) {
        val state = _uiState.value
        if (!state.canRecover) return
        launch(
            repository = { authRepository.recover(state.email, turnstileToken) },
            success = false,
            successMessage = "Reset request sent — check your email (and spam folder).",
        )
    }

    fun recoverReset() {
        val state = _uiState.value
        if (!state.canReset) return
        launch(
            repository = { authRepository.recoverReset(state.code, state.password1) },
            success = false,
            successMessage = "Password reset — sign in with your new password.",
        )
    }

    fun verifyEmail(turnstileToken: String) {
        val state = _uiState.value
        if (!state.canRecover) return
        launch(
            repository = { authRepository.verifyEmail(state.email, turnstileToken) },
            success = false,
            successMessage = "Verification email sent.",
        )
    }

    fun verifyCode() {
        val state = _uiState.value
        if (!state.canVerifyCode) return
        launch(
            repository = { authRepository.verifyCode(state.code) },
            success = false,
            successMessage = "Email verified.",
        )
    }

    /** Authorize URL for [provider]; the screen opens it in a Custom Tab. */
    fun startOAuth(provider: OAuthProvider, onUrl: (String) -> Unit) {
        viewModelScope.launch {
            _uiState.update { it.copy(busy = true, error = null) }
            runCatching { authRepository.authorizeUrl(provider) }
                .onSuccess(onUrl)
                .onFailure { e -> _uiState.update { it.copy(error = e.message) } }
            _uiState.update { it.copy(busy = false) }
        }
    }

    private fun launch(
        repository: suspend () -> Any?,
        success: Boolean,
        successMessage: String? = null,
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(busy = true, error = null, message = null) }
            runCatching { repository() }
                .onSuccess { result ->
                    _uiState.update {
                        it.copy(
                            busy = false,
                            done = success,
                            message = successMessage
                                ?: (result as? String)
                                ?: "Done",
                        )
                    }
                }
                .onFailure { e ->
                    _uiState.update { it.copy(busy = false, error = e.message ?: "Something went wrong") }
                }
        }
    }
}