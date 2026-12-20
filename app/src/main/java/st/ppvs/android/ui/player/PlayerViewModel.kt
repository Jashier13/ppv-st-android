package st.ppvs.android.ui.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import st.ppvs.android.adblock.AdFilterEngine
import st.ppvs.android.data.repo.FavoritesRepository
import st.ppvs.android.data.repo.StreamsRepository
import st.ppvs.android.data.repo.WatchHistoryRepository
import st.ppvs.android.domain.Stream
import st.ppvs.android.domain.StreamDetail
import st.ppvs.android.domain.Substream
import st.ppvs.android.player.NativePlaybackGate
import st.ppvs.android.player.PlayerSource
import st.ppvs.android.player.PlayerSourceResolver
import javax.inject.Inject

/**
 * UDF state for the stream player screen. [detail] is the rich record from
 * `/api/streams/{id}`; [fallback] is the cached-schedule [Stream] shown when
 * the detail call fails (the player still works — the schedule carries the
 * `iframe` URL). [source] is what the player loads; switching quality/substream
 * replaces it via [switchTo].
 */
data class PlayerUiState(
    val streamId: Long = 0,
    val loading: Boolean = false,
    val detail: StreamDetail? = null,
    val fallback: Stream? = null,
    val source: PlayerSource? = null,
    /** Soft-fail message (detail fetch failed, SSL rejected, …). */
    val error: String? = null,
) {
    val substreams: List<Substream> get() = detail?.substreams.orEmpty()

    val displayName: String? get() = detail?.name ?: fallback?.name
    val poster: String? get() = detail?.poster ?: fallback?.poster
    val sourceTag: String? get() = detail?.sourceTag ?: fallback?.sourceTag
    val viewers: Long? get() = detail?.viewers ?: fallback?.viewers
    val startsAt: Long get() = detail?.startTimestamp ?: fallback?.startsAt ?: 0
    val alwaysLive: Boolean get() = detail?.let { it.startTimestamp == 0L } ?: (fallback?.alwaysLive ?: false)
    val tag: String? get() = detail?.tag ?: fallback?.tag
    /** `uri_name` slug — `StreamDetail.uri` on the detail path, `uriName` on the cached fallback. */
    val uriName: String? get() = detail?.uri?.takeIf { it.isNotBlank() } ?: fallback?.uriName
}

@HiltViewModel
class PlayerViewModel @Inject constructor(
    private val repository: StreamsRepository,
    /** Ad-blocking engine (Phase 4) attached to the player by the screen. */
    val adFilter: AdFilterEngine,
    /** Phase 8: app-scoped flag read by MainActivity's auto-PiP on home. */
    val nativePlaybackGate: NativePlaybackGate,
    /** Followed streams — drives the player's heart toggle. */
    private val favoritesRepository: FavoritesRepository,
    /** "Recently watched" — every successful load records a snapshot. */
    private val watchHistoryRepository: WatchHistoryRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(PlayerUiState())
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    /** Followed stream ids; the screen checks membership for [streamId]. */
    val favoriteIds: StateFlow<Set<Long>> = favoritesRepository.observeIds()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    /** Load detail for [streamId]; on failure fall back to the cached schedule entry. */
    fun load(streamId: Long) {
        _uiState.value = PlayerUiState(streamId = streamId, loading = true)
        viewModelScope.launch {
            repository.detail(streamId)
                .onSuccess { detail ->
                    _uiState.value = PlayerUiState(
                        streamId = streamId,
                        detail = detail,
                        source = PlayerSourceResolver.resolve(detail),
                    )
                    watchHistoryRepository.record(
                        Stream(
                            id = detail.id,
                            name = detail.name,
                            poster = detail.poster,
                            tag = detail.tag,
                        ),
                    )
                }
                .onFailure { error ->
                    val cached = repository.cachedOnce()
                        ?.categories
                        ?.flatMap { it.streams }
                        ?.firstOrNull { it.id == streamId }
                    _uiState.value = PlayerUiState(
                        streamId = streamId,
                        error = error.message ?: "Could not load stream",
                        fallback = cached,
                        source = cached?.let { PlayerSourceResolver.resolve(it) },
                    )
                    // The fallback still means "user is watching" — record it too.
                    cached?.let { watchHistoryRepository.record(it) }
                }
        }
    }

    /** "Change Stream" switcher: play a substream instead of the default source. */
    fun switchTo(substream: Substream) {
        _uiState.value = _uiState.value.copy(
            source = PlayerSourceResolver.resolve(substream),
            error = null,
        )
    }

    /** Follow/unfollow the currently loaded stream (snapshot from detail/fallback). */
    fun toggleFavorite() {
        val s = _uiState.value
        val stream = Stream(
            id = s.streamId,
            name = s.displayName.orEmpty(),
            poster = s.poster,
            tag = s.tag,
        )
        viewModelScope.launch { favoritesRepository.toggle(stream) }
    }

    fun retry() = load(_uiState.value.streamId)
}