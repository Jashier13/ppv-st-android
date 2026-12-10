package st.ppvs.android.player

import st.ppvs.android.adblock.AdFilterEngine

/**
 * Player abstraction (tech-stack doc §2.5): v1 is [WebViewPlayer] (iframe
 * embeds), v2 adds a Media3Player for `m3u8` sources behind the same
 * interface.
 *
 * Quality switching is expressed as a fresh [load] with the chosen substream's
 * source — the player holds no quality state of its own; the UI's
 * "Change Stream" switcher decides what to load next.
 */
interface PlayerView {

    /** Load and start playback of [source]. Call again to switch quality/substream. */
    fun load(source: PlayerSource)

    /** Attach the ad-filter engine (Phase 4 wires Edsuns through this); null disables filtering. */
    fun setAdFilter(engine: AdFilterEngine?)

    /** Keep the screen awake while playing (player state requirement). */
    fun setKeepScreenOn(enabled: Boolean)

    /** Stop playback and free native resources. */
    fun release()
}