package st.ppvs.android.data.repo

import android.app.Application
import android.net.Uri
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.extension.ExtendWith
import org.robolectric.annotation.Config
import org.robolectric.junit.jupiter.RobolectricExtension
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import st.ppvs.android.data.api.AuthApi
import st.ppvs.android.data.auth.PendingOAuth
import st.ppvs.android.data.auth.SessionStore
import st.ppvs.android.domain.AuthMessageResponse
import st.ppvs.android.domain.AuthResponse
import st.ppvs.android.domain.AuthStateResponse
import st.ppvs.android.domain.AuthUser
import st.ppvs.android.domain.OAuthProvider

/**
 * AuthRepository behaviour (Phase 7): login persists session+state, logout
 * clears even when the server call fails, state refresh logs out on server
 * rejection, and the OAuth callback enforces the pending-nonce contract.
 *
 * Robolectric: [Uri.parse] is a stubbed android.net.Uri on the plain JVM.
 */
@ExtendWith(RobolectricExtension::class)
@Config(sdk = [36], application = Application::class)
class AuthRepositoryTest {

    private val api = mockk<AuthApi>()
    private val sessionStore = mockk<SessionStore>(relaxed = true)
    private val pendingOAuth = mockk<PendingOAuth>(relaxed = true)
    private val repo = AuthRepository(api, sessionStore, pendingOAuth)

    // -- email flows -----------------------------------------------------------

    @Test
    fun `login persists session and user state`() = runTest {
        coEvery { api.login("tester", "pw") } returns AuthResponse(
            success = true,
            session = "sess-1",
            state = AuthUser(id = 42, username = "tester"),
        )
        val user = repo.login("tester", "pw")

        assertEquals("tester", user.username)
        coVerify { sessionStore.save("sess-1", match { it?.username == "tester" }) }
    }

    @Test
    fun `login failure throws with the server error`() = runTest {
        coEvery { api.login(any(), any()) } returns
            AuthResponse(success = false, error = "Invalid credentials")
        val e = assertThrows(IllegalArgumentException::class.java) {
            kotlinx.coroutines.runBlocking { repo.login("x", "y") }
        }
        assertEquals("Invalid credentials", e.message)
    }

    @Test
    fun `logout clears local state even when the server call fails`() = runTest {
        coEvery { api.logout() } throws java.io.IOException("offline")
        repo.logout()
        coVerify { sessionStore.clear() }
    }

    @Test
    fun `state refresh keeps user on success and logs out on rejection`() = runTest {
        every { sessionStore.currentSession() } returns "sess-1"
        coEvery { api.state() } returns
            AuthStateResponse(success = true, state = AuthUser(id = 1, username = "fresh"))
        assertEquals("fresh", repo.refreshState()?.username)
        coVerify { sessionStore.updateUser(match { it.username == "fresh" }) }

        coEvery { api.state() } returns
            AuthStateResponse(success = false, message = "logged out")
        assertNull(repo.refreshState())
        coVerify { sessionStore.clear() }
    }

    @Test
    fun `register forwards the turnstile token`() = runTest {
        coEvery { api.register("u", "e", "p1", "p2", "ts") } returns
            AuthMessageResponse(success = true, message = "ok")
        assertEquals("ok", repo.register("u", "e", "p1", "p2", "ts"))
    }

    // -- OAuth -------------------------------------------------------------------

    @Test
    fun `authorize url begins a pending login and returns the provider url`() = runTest {
        coEvery { pendingOAuth.begin("discord") } returns "nonce-9"
        val url = repo.authorizeUrl(OAuthProvider.DISCORD)
        assertTrue(url.contains("state=nonce-9"), url)
        coVerify { pendingOAuth.begin("discord") }
    }

    @Test
    fun `complete OAuth validates the nonce and persists the session`() = runTest {
        coEvery { pendingOAuth.currentProvider() } returns "discord"
        coEvery { pendingOAuth.validate("nonce-9", "discord") } returns true
        coEvery {
            api.oauthCallback("code-1", "android", OAuthProvider.CALLBACK_URI)
        } returns AuthResponse(
            success = true,
            session = "oauth-sess",
            state = AuthUser(id = 3, username = "oauthy"),
        )

        val user = repo.completeOAuth(
            Uri.parse("https://oauth.ppvservices.st/auth/callback?code=code-1&state=nonce-9"),
        )
        assertEquals("oauthy", user.username)
        coVerify { sessionStore.save("oauth-sess", match { it?.username == "oauthy" }) }
    }

    @Test
    fun `complete OAuth rejects a state mismatch`() = runTest {
        coEvery { pendingOAuth.currentProvider() } returns "discord"
        coEvery { pendingOAuth.validate("wrong", "discord") } returns false
        val e = assertThrows(IllegalStateException::class.java) {
            kotlinx.coroutines.runBlocking {
                repo.completeOAuth(
                    Uri.parse("https://oauth.ppvservices.st/auth/callback?code=c&state=wrong"),
                )
            }
        }
        assertTrue(e.message.orEmpty().contains("state mismatch"))
    }

    // -- callback parsing ----------------------------------------------------------

    @Test
    fun `parseCallback accepts the app link and the custom scheme, rejects the rest`() {
        val ok = AuthRepository.parseCallback(
            Uri.parse("https://oauth.ppvservices.st/auth/callback?code=c&state=s"),
        )
        assertTrue(ok is OAuthCallbackParams.Code)
        assertEquals("c", (ok as OAuthCallbackParams.Code).code)

        val scheme = AuthRepository.parseCallback(Uri.parse("ppvs://auth/callback?code=c&state=s"))
        assertTrue(scheme is OAuthCallbackParams.Code)

        val err = AuthRepository.parseCallback(
            Uri.parse("https://oauth.ppvservices.st/auth/callback?error=access_denied"),
        )
        assertTrue(err is OAuthCallbackParams.ProviderError)

        assertTrue(
            AuthRepository.parseCallback(Uri.parse("https://ppv.st/auth/callback"))
                is OAuthCallbackParams.Malformed,
        )
        assertTrue(
            AuthRepository.parseCallback(Uri.parse("https://oauth.ppvservices.st/other"))
                is OAuthCallbackParams.Malformed,
        )
    }
}