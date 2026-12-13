package st.ppvs.android.player

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Phase 8: the auto-PiP flag MainActivity.onUserLeaveHint reads. */
class NativePlaybackGateTest {

    @Test
    fun `gate starts inactive and toggles with native playback`() {
        val gate = NativePlaybackGate()
        assertFalse(gate.active)

        gate.setActive(true)
        assertTrue(gate.active)

        gate.setActive(false)
        assertFalse(gate.active)
    }
}