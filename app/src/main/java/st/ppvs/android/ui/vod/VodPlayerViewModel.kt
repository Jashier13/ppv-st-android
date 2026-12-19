package st.ppvs.android.ui.vod

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import st.ppvs.android.adblock.AdFilterEngine
import st.ppvs.android.data.repo.VodRepository
import st.ppvs.android.domain.VodDetail
import st.ppvs.android.player.NativePlaybackGate
import st.ppvs.android.player.PlayerSource
import st.ppvs.android.player.PlayerSourceResolver
import javax.inject.Inject

data class VodPlayerUiState(
    val vodId: Long = 0,
    val loading: Boolean = false,
    val detail: VodDetail? = null,
    val source: PlayerSource? = null,
    val error: String? = null,
)

/**
 * VOD player state: detail from `/api/vods/{id}`, [source] resolved by
 * [PlayerSourceResolver] (`playlist` → native HLS, `iframe` → WebView).
 * Recommended rows join to playable ids by `uri_name` via [VodRepository].
 */
@HiltViewModel
class VodPlayerViewModel @Inject constructor(
    private val repository: VodRepository,
    /** Ad-blocking engine attached to the WebView fallback player. */
    val adFilter: AdFilterEngine,
    /** App-scoped flag read by MainActivity's auto-PiP on home. */
    val nativePlaybackGate: NativePlaybackGate,
) : ViewModel() {

    private val _uiState = MutableStateFlow(VodPlayerUiState())
    val uiState: StateFlow<VodPlayerUiState> = _uiState.asStateFlow()

    fun load(vodId: Long) {
        _uiState.value = VodPlayerUiState(vodId = vodId, loading = true)
        viewModelScope.launch {
            repository.detail(vodId)
                .onSuccess { detail ->
                    _uiState.value = VodPlayerUiState(
                        vodId = vodId,
                        detail = detail,
                        source = PlayerSourceResolver.resolve(detail),
                    )
                }
                .onFailure { error ->
                    _uiState.value = VodPlayerUiState(
                        vodId = vodId,
                        error = error.message ?: "Could not load VOD",
                    )
                }
        }
    }

    /** Resolve a recommended row to a playable id, or null when the list cache has no match. */
    fun recommendedId(uriName: String?): Long? = repository.findIdByUriName(uriName)

    fun retry() = load(_uiState.value.vodId)
}
