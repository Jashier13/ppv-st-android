package st.ppvs.android.player

/**
 * A playable source resolved from the API at runtime — the embed host is
 * never hardcoded (`ppv-st-research.md` §6: embed domains rotate, always read
 * `iframe` / `sources[].data` from the API).
 */
sealed interface PlayerSource {
    /** Resolved URL (embed page or playlist). */
    val url: String

    /** Human-readable label (source name / quality tag) for the UI. */
    val label: String?

    /** Third-party iframe embed — today's only live type (`type: "iframe"`). */
    data class Iframe(override val url: String, override val label: String? = null) : PlayerSource

    /**
     * Direct HLS playlist (`sources[].type == "m3u8"` / the `m3u8` field).
     * Phase 8: the screen plays this with the native Media3Player (service
     * backing → PiP + background audio); the WebView player remains the
     * fallback for [Iframe] sources.
     */
    data class Hls(override val url: String, override val label: String? = null) : PlayerSource
}