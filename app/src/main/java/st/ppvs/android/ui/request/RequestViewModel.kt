package st.ppvs.android.ui.request

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import st.ppvs.android.data.repo.StreamsRepository
import st.ppvs.android.domain.StreamRequest
import javax.inject.Inject

/**
 * UDF state for the stream-request screen (Phase 6 — the site's `/request`).
 * The endpoint is auth-gated server-side today ("You must be logged in to
 * perform this action."), so an auth rejection is surfaced as
 * [authRequired] — the screen then offers the on-site page via a Custom Tab.
 */
data class RequestUiState(
    val name: String = "",
    val url: String = "",
    val notes: String = "",
    val sending: Boolean = false,
    val sent: Boolean = false,
    val error: String? = null,
    val authRequired: Boolean = false,
) {
    val canSubmit: Boolean get() = name.isNotBlank() && !sending
}

@HiltViewModel
class RequestViewModel @Inject constructor(
    private val repository: StreamsRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(RequestUiState())
    val uiState: StateFlow<RequestUiState> = _uiState.asStateFlow()

    fun onNameChange(value: String) =
        _uiState.update { it.copy(name = value, error = null, authRequired = false) }

    fun onUrlChange(value: String) = _uiState.update { it.copy(url = value) }

    fun onNotesChange(value: String) = _uiState.update { it.copy(notes = value) }

    fun submit() {
        val state = _uiState.value
        if (!state.canSubmit) return
        _uiState.update { it.copy(sending = true, error = null, authRequired = false) }
        viewModelScope.launch {
            val result = runCatching {
                repository.requestStream(
                    StreamRequest(
                        name = state.name.trim(),
                        url = state.url.trim().ifBlank { null },
                        notes = state.notes.trim().ifBlank { null },
                    ),
                )
            }
            _uiState.update { current ->
                result.fold(
                    onSuccess = { response ->
                        if (response.success) {
                            current.copy(sending = false, sent = true, error = null)
                        } else {
                            val message = response.error ?: "The request was rejected"
                            current.copy(
                                sending = false,
                                error = message,
                                authRequired = isAuthError(message),
                            )
                        }
                    },
                    onFailure = { error ->
                        val message = error.message ?: "Network error — try again"
                        current.copy(
                            sending = false,
                            error = message,
                            authRequired = isAuthError(message),
                        )
                    },
                )
            }
        }
    }

    companion object {
        /** The API's auth gate wording (verified live 2026-12-11). */
        fun isAuthError(message: String?): Boolean =
            message != null &&
                (message.contains("logged in", ignoreCase = true) ||
                    message.contains("log in", ignoreCase = true) ||
                    message.contains("auth", ignoreCase = true))
    }
}