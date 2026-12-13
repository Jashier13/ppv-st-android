package st.ppvs.android.ui.messages

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import st.ppvs.android.data.api.AuthApi
import st.ppvs.android.domain.DmMessage
import javax.inject.Inject

data class MessagesUiState(
    val userId: Long = 0,
    val messages: List<DmMessage> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null,
)

/**
 * DM conversation state (Phase 7 — the site's `/messages/{id}`). The thread
 * endpoint answers `{success, data}` for authenticated sessions; the payload
 * shape is not observable without an account, so parsing is tolerant and the
 * screen is read-only until a send contract is confirmed.
 */
@HiltViewModel
class MessagesViewModel @Inject constructor(
    private val api: AuthApi,
) : ViewModel() {

    private val _uiState = MutableStateFlow(MessagesUiState())
    val uiState: StateFlow<MessagesUiState> = _uiState.asStateFlow()

    fun load(userId: Long) {
        if (_uiState.value.userId == userId && _uiState.value.messages.isNotEmpty()) return
        _uiState.value = MessagesUiState(userId = userId, loading = true)
        viewModelScope.launch {
            runCatching { api.messages(userId) }
                .onSuccess { response ->
                    _uiState.update {
                        it.copy(
                            loading = false,
                            messages = response.data?.messages ?: emptyList(),
                            error = if (response.success) null else response.error,
                        )
                    }
                }
                .onFailure { e ->
                    _uiState.update { it.copy(loading = false, error = e.message) }
                }
        }
    }

    fun refresh() = load(_uiState.value.userId)
}