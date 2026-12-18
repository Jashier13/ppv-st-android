package st.ppvs.android.player

import android.content.Context
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.ui.PlayerView as Media3UiPlayerView
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import st.ppvs.android.adblock.AdFilterEngine

/**
 * v2 player (Phase 8): Media3/ExoPlayer for direct HLS (`m3u8`) sources,
 * behind the same [PlayerView] interface as [WebViewPlayer]. The screen
 * routes `PlayerSource.Hls` here and keeps [WebViewPlayer] for iframe embeds
 * (the fallback when the API offers no playlist).
 *
 * The [Player] instance is owned by [PpvsPlaybackService] (the background
 * audio session service) and handed in by the screen after the MediaController
 * connects — so playback survives home-button backgrounding and PiP, and the
 * notification/media-button controls act on the very same player.
 *
 * Consequences of that ownership:
 * - [release] only detaches this player's UI and listener; it does *not*
 *   stop or release the [Player] (the service does, on stop/task-removal).
 * - [setAdFilter] is a no-op: ad blocking is a WebView-DOM mechanism
 *   (Phase 4); a native HLS pipeline has no subresources to intercept.
 *
 * Quality switching is a fresh [load] with the chosen substream's source —
 * same contract as [WebViewPlayer]; the player holds no quality state.
 */
class Media3Player(
    context: Context,
    private val player: Player,
) : PlayerView {

    /** Render surface + transport controls (media3-ui). Attach via AndroidView. */
    val playerView: Media3UiPlayerView = Media3UiPlayerView(context).apply {
        useController = true
        // NB: qualified — inside `apply`, `player` would resolve to the
        // PlayerView's own (null) property, not the constructor argument.
        setPlayer(this@Media3Player.player)
    }

    /** Fired on playback error (fail soft — the screen offers a retry). */
    var onPlayerError: ((String) -> Unit)? = null

    /**
     * Distinct video heights the current stream offers (desc, e.g.
     * [1080, 720, 480]) — the quality selector's option list. Empty until
     * tracks are known (single-bitrate streams stay on "Auto" only).
     */
    private val _qualityHeights = MutableStateFlow(videoHeights(player.currentTracks))
    val qualityHeights: StateFlow<List<Int>> = _qualityHeights.asStateFlow()

    private val listener = object : Player.Listener {
        override fun onPlayerError(error: PlaybackException) {
            onPlayerError?.invoke(error.errorCodeName ?: "Playback failed")
        }

        override fun onTracksChanged(tracks: Tracks) {
            _qualityHeights.value = videoHeights(tracks)
        }
    }

    init {
        player.addListener(listener)
    }

    override fun load(source: PlayerSource) {
        when (source) {
            is PlayerSource.Hls -> {
                val builder = MediaItem.Builder().setUri(source.url)
                // Label rides in media metadata → notification title.
                source.label?.takeIf { it.isNotBlank() }?.let { label ->
                    builder.setMediaMetadata(
                        MediaMetadata.Builder().setTitle(label).build(),
                    )
                }
                player.setMediaItem(builder.build())
                player.prepare()
                player.play()
            }
            // Native playback has no iframe renderer; the screen routes
            // Iframe sources to WebViewPlayer. Defensive no-op.
            is PlayerSource.Iframe -> Unit
        }
    }

    override fun setAdFilter(engine: AdFilterEngine?) {
        // No-op: the Edsuns engine filters WebView subresources/scripts;
        // a native HLS pipeline has neither. Kept for interface symmetry.
    }

    override fun setKeepScreenOn(enabled: Boolean) {
        playerView.keepScreenOn = enabled
    }

    override fun release() {
        player.removeListener(listener)
        playerView.setPlayer(null)
    }
}

/**
 * Distinct positive video heights across [tracks]' groups, descending —
 * the quality selector's option list. Pure so it is unit-testable without
 * a player.
 */
fun videoHeights(tracks: Tracks): List<Int> =
    tracks.groups
        .filter { it.type == C.TRACK_TYPE_VIDEO }
        .flatMap { group ->
            (0 until group.length).map { i -> group.getTrackFormat(i).height }
        }
        .filter { it > 0 }
        .distinct()
        .sortedDescending()