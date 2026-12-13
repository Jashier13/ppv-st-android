package st.ppvs.android.data.auth

import android.app.Application
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.junit.jupiter.RobolectricExtension
import st.ppvs.android.domain.AuthUser
import java.util.Base64

/**
 * Session storage round-trip (Phase 7): the encrypted session survives a
 * "process restart" (fresh [SessionStore] over the same DataStore), and
 * clear() wipes both session and user.
 *
 * Robolectric provides the DataStore; the manifest's PpvsApplication is
 * bypassed with a bare Application (its Hilt injection would need the whole
 * graph). The cipher is a test double: Robolectric's keystore shim rejects
 * caller-provided GCM IVs, so the real [KeystoreSessionCipher] is exercised
 * on device instead — the persistence logic under test here is cipher-agnostic.
 */
@ExtendWith(RobolectricExtension::class)
@Config(sdk = [36], application = Application::class)
class SessionStoreTest {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    /** Stand-in for the Keystore cipher: base64 with a marker prefix. */
    private val testCipher = object : SessionCipher {
        override fun encrypt(plain: String): String =
            "enc:" + Base64.getEncoder().encodeToString(plain.toByteArray())

        override fun decrypt(encoded: String): String =
            String(Base64.getDecoder().decode(encoded.removePrefix("enc:")))
    }

    private fun store() = SessionStore(RuntimeEnvironment.getApplication(), json, testCipher)

    @Test
    fun `save then re-initialize restores session and user`() = runTest {
        val first = store()
        first.initialize()
        first.save("sess-1", AuthUser(id = 42, username = "tester", vip = true))

        // Fresh instances over the same DataStore = process restart.
        val second = store()
        second.initialize()
        assertEquals("sess-1", second.currentSession())
        assertEquals("tester", second.user.value?.username)
        assertEquals(true, second.user.value?.vip)
    }

    @Test
    fun `clear wipes session and user`() = runTest {
        val store = store()
        store.initialize()
        store.save("sess-1", AuthUser(id = 1, username = "x"))
        store.clear()
        assertNull(store.currentSession())
        assertNull(store.user.value)

        val reloaded = store()
        reloaded.initialize()
        assertNull(reloaded.currentSession())
    }

    @Test
    fun `initialize with nothing stored is a no-op`() = runTest {
        val store = store()
        store.initialize()
        assertTrue(store.initialized)
        assertNull(store.currentSession())
    }
}