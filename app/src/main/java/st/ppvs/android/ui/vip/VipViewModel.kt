package st.ppvs.android.ui.vip

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import st.ppvs.android.data.api.AuthApi
import st.ppvs.android.domain.VipStatus
import javax.inject.Inject

data class VipUiState(
    val status: VipStatus? = null,
    val loading: Boolean = false,
    val error: String? = null,
)

/** VIP settings state (Phase 7 — the site's `/settings/vip`). */
@HiltViewModel
class VipViewModel @Inject constructor(
    private val api: AuthApi,
) : ViewModel() {

    private val _uiState = MutableStateFlow(VipUiState())
    val uiState: StateFlow<VipUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    fun load() {
        _uiState.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            runCatching { api.vip() }
                .onSuccess { response ->
                    _uiState.update {
                        it.copy(
                            loading = false,
                            status = response.data,
                            error = if (response.success) null else response.error,
                        )
                    }
                }
                .onFailure { e -> _uiState.update { it.copy(loading = false, error = e.message) } }
        }
    }
}