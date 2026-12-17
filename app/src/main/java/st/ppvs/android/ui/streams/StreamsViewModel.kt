package st.ppvs.android.ui.streams

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import st.ppvs.android.data.repo.FavoritesRepository
import st.ppvs.android.data.repo.Schedule
import st.ppvs.android.data.reminder.StreamReminderScheduler
import st.ppvs.android.data.repo.StreamsRepository
import st.ppvs.android.domain.Stream
import javax.inject.Inject

/** UDF state for the home/screen listings (Phase 2 consumes this). */
data class StreamsUiState(
    val loading: Boolean = false,
    val schedule: Schedule? = null,
    val error: String? = null,
    /** Followed stream ids — drives the card heart toggles. */
    val favoriteIds: Set<Long> = emptySet(),
)

@HiltViewModel
class StreamsViewModel @Inject constructor(
    private val repository: StreamsRepository,
    /** Keeps pending stream-start reminders in sync with every schedule load. */
    private val reminderScheduler: StreamReminderScheduler,
    /** Followed streams (local Room table). */
    private val favoritesRepository: FavoritesRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(StreamsUiState())
    val uiState: StateFlow<StreamsUiState> = _uiState.asStateFlow()

    init {
        // Show the cached schedule immediately, then refresh from the network.
        viewModelScope.launch {
            repository.cachedOnce()?.let { cached ->
                _uiState.value = _uiState.value.copy(schedule = cached)
                reminderScheduler.sync(cached)
            }
        }
        // Favorites react live: hearting a stream anywhere updates every list.
        viewModelScope.launch {
            favoritesRepository.observeIds().collect { ids ->
                _uiState.update { it.copy(favoriteIds = ids) }
            }
        }
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(loading = true, error = null)
            repository.refresh()
                .onSuccess { schedule ->
                    _uiState.value = _uiState.value.copy(loading = false, schedule = schedule)
                    reminderScheduler.sync(schedule)
                }
                .onFailure { error ->
                    // Keep any cached schedule visible; surface the error alongside.
                    _uiState.value = _uiState.value.copy(
                        loading = false,
                        error = error.message ?: "Network error",
                    )
                }
        }
    }

    /** Follow/unfollow [stream]; the favoriteIds flow updates the hearts. */
    fun toggleFavorite(stream: Stream) {
        viewModelScope.launch { favoritesRepository.toggle(stream) }
    }

    fun detail(id: Long, onResult: (Result<st.ppvs.android.domain.StreamDetail>) -> Unit) {
        viewModelScope.launch { onResult(repository.detail(id)) }
    }
}