package st.ppvs.android.player

import javax.inject.Inject
import javax.inject.Singleton

/**
 * App-scoped flag: native (Media3) playback is active on screen.
 *
 * [MainActivity.onUserLeaveHint] reads it to decide whether the home button
 * should drop into PiP instead of a plain background stop — only meaningful
 * while the native player is composed (iframe playback has no surface to
 * shrink into a PiP window).
 */
@Singleton
class NativePlaybackGate @Inject constructor() {

    @Volatile
    var active: Boolean = false
        private set

    fun setActive(active: Boolean) {
        this.active = active
    }
}