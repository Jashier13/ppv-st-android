package st.ppvs.android.ui.multiview

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import st.ppvs.android.adblock.AdFilterEngine
import st.ppvs.android.data.repo.StreamsRepository
import st.ppvs.android.domain.Stream
import st.ppvs.android.domain.StreamCategory
import javax.inject.Inject

/** One of the two multiview panes. */
enum class MultiviewSlot { A, B }

/**
 * UDF state for the multiview screen (Phase 6 — the site's `/multiview`):
 * two independent panes, each playing one stream's embed. The candidate list
 * is the cached schedule (multiview follows the live schedule, not VOD); when
 * it first arrives, the first two playable streams pre-fill the panes.
 */
data class MultiviewUiState(
    val categories: List<StreamCategory> = emptyList(),
    val loading: Boolean = true,
    val slotA: Stream? = null,
    val slotB: Stream? = null,
) {
    /** Playable streams (an `iframe` URL is all the WebView player needs). */
    val playableStreams: List<Stream> get() = categories.flatMap { it.streams }

    fun slot(slot: MultiviewSlot): Stream? = when (slot) {
        MultiviewSlot.A -> slotA
        MultiviewSlot.B -> slotB
    }
}

@HiltViewModel
class MultiviewViewModel @Inject constructor(
    private val repository: StreamsRepository,
    /** Ad-blocking engine (Phase 4) attached to both panes by the screen. */
    val adFilter: AdFilterEngine,
) : ViewModel() {

    private val _uiState = MutableStateFlow(MultiviewUiState())
    val uiState: StateFlow<MultiviewUiState> = _uiState.asStateFlow()

    private var autoFilled = false

    init {
        viewModelScope.launch {
            repository.cached().collect { schedule ->
                _uiState.update { current ->
                    current.copy(
                        categories = schedule?.categories.orEmpty(),
                        loading = schedule == null && current.loading,
                    )
                }
                autoFillIfEmpty()
            }
        }
    }

    fun select(slot: MultiviewSlot, stream: Stream) {
        _uiState.update { current ->
            when (slot) {
                MultiviewSlot.A -> current.copy(slotA = stream)
                MultiviewSlot.B -> current.copy(slotB = stream)
            }
        }
    }

    fun clear(slot: MultiviewSlot) {
        _uiState.update { current ->
            when (slot) {
                MultiviewSlot.A -> current.copy(slotA = null)
                MultiviewSlot.B -> current.copy(slotB = null)
            }
        }
    }

    /** First run only: pre-fill empty panes with the first two playable streams. */
    private fun autoFillIfEmpty() {
        if (autoFilled) return
        val state = _uiState.value
        val playable = state.playableStreams.filter { !it.iframe.isNullOrBlank() }
        if (playable.size < 2) return
        autoFilled = true
        _uiState.update { current ->
            current.copy(
                slotA = current.slotA ?: playable[0],
                slotB = current.slotB ?: playable[1],
            )
        }
    }
}