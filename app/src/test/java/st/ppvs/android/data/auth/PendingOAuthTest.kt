package st.ppvs.android.data.auth

import android.app.Application
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.junit.jupiter.RobolectricExtension

/**
 * Pending-OAuth nonce contract (Phase 7): begin → validate once; a wrong
 * nonce, wrong provider, or expiry all reject. Expiry mirrors the site's
 * callback page (10 minutes).
 */
@ExtendWith(RobolectricExtension::class)
@Config(sdk = [36], application = Application::class)
class PendingOAuthTest {

    private fun store() = PendingOAuth(RuntimeEnvironment.getApplication())

    @Test
    fun `begin then validate succeeds once`() = runTest {
        val store = store()
        val nonce = store.begin("discord")
        assertNotNull(nonce)
        assertTrue(store.validate(nonce, "discord"))
        // Single-use: a replay is rejected.
        assertFalse(store.validate(nonce, "discord"))
    }

    @Test
    fun `wrong provider or nonce rejects`() = runTest {
        val store = store()
        val nonce = store.begin("twitch")
        assertFalse(store.validate(nonce, "discord"))

        val store2 = store()
        val nonce2 = store2.begin("discord")
        assertFalse(store2.validate("other", "discord"))
    }

    @Test
    fun `expired attempt rejects`() = runTest {
        var clock = 1_000_000L
        val store = PendingOAuth(RuntimeEnvironment.getApplication()).also { it.now = { clock } }
        val nonce = store.begin("discord")
        assertTrue(store.validate(nonce, "discord"))

        // Push the clock past the 10-minute window: a new attempt must reject.
        clock += PendingOAuth.MAX_AGE_MS + 1
        val nonce2 = store.begin("discord")
        clock += PendingOAuth.MAX_AGE_MS + 1
        assertFalse(store.validate(nonce2, "discord"))
    }
}