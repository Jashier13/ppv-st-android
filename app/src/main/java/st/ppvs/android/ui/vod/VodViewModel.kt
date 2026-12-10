package st.ppvs.android.ui.vod

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import st.ppvs.android.data.repo.VodRepository
import st.ppvs.android.domain.VodCategory
import javax.inject.Inject

data class VodUiState(
    val loading: Boolean = false,
    val categories: List<VodCategory> = emptyList(),
    val error: String? = null,
)

@HiltViewModel
class VodViewModel @Inject constructor(
    private val repository: VodRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(VodUiState())
    val uiState: StateFlow<VodUiState> = _uiState.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(loading = true, error = null)
            repository.refresh()
                .onSuccess { categories ->
                    _uiState.value = _uiState.value.copy(loading = false, categories = categories)
                }
                .onFailure { error ->
                    _uiState.value = _uiState.value.copy(
                        loading = false,
                        error = error.message ?: "Network error",
                    )
                }
        }
    }
}