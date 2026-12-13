package st.ppvs.android.ui.blocks

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import st.ppvs.android.data.api.AuthApi
import st.ppvs.android.domain.BlockedUser
import javax.inject.Inject

data class BlocksUiState(
    val blocks: List<BlockedUser> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null,
)

/** Block-list state (Phase 7 — the site's `/user/blocks`). */
@HiltViewModel
class BlocksViewModel @Inject constructor(
    private val api: AuthApi,
) : ViewModel() {

    private val _uiState = MutableStateFlow(BlocksUiState())
    val uiState: StateFlow<BlocksUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    fun load() {
        _uiState.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            runCatching { api.blocks() }
                .onSuccess { response ->
                    _uiState.update {
                        it.copy(
                            loading = false,
                            blocks = response.data,
                            error = if (response.success) null else response.error,
                        )
                    }
                }
                .onFailure { e -> _uiState.update { it.copy(loading = false, error = e.message) } }
        }
    }

    fun unblock(userId: Long) {
        viewModelScope.launch {
            runCatching { api.unblock(userId) }
            // Re-read on success or failure alike: the list is the truth.
            load()
        }
    }
}