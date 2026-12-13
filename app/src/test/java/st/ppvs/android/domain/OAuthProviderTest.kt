package st.ppvs.android.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * OAuth authorize-URL shape (Phase 7). The client ids are the site's own
 * (runtimeConfig discordClientId/twitchClientId, verified in its HTML
 * payload); the callback is the site-wide `oauth.ppvservices.st` URI.
 */
class OAuthProviderTest {

    @Test
    fun `discord authorize url carries client id, callback, code flow, scope and state`() {
        val url = OAuthProvider.DISCORD.authorizeUrl(state = "nonce-1")
        assertTrue(url.startsWith("https://discord.com/oauth2/authorize?"), url)
        assertTrue(url.contains("client_id=1482767197116825671"), url)
        assertTrue(
            url.contains("redirect_uri=https%3A%2F%2Foauth.ppvservices.st%2Fauth%2Fcallback"),
            url,
        )
        assertTrue(url.contains("response_type=code"), url)
        assertTrue(url.contains("scope=identify%20email"), url)
        assertTrue(url.contains("state=nonce-1"), url)
    }

    @Test
    fun `twitch authorize url carries client id, callback, code flow, scope and state`() {
        val url = OAuthProvider.TWITCH.authorizeUrl(state = "nonce-2")
        assertTrue(url.startsWith("https://id.twitch.tv/oauth2/authorize?"), url)
        assertTrue(url.contains("client_id=uvqlky91pmswvt33sipde8zhx3xifv"), url)
        assertTrue(
            url.contains("redirect_uri=https%3A%2F%2Foauth.ppvservices.st%2Fauth%2Fcallback"),
            url,
        )
        assertTrue(url.contains("response_type=code"), url)
        assertTrue(url.contains("scope=user%3Aread%3Aemail"), url)
        assertTrue(url.contains("state=nonce-2"), url)
    }

    @Test
    fun `callback uri is the site-wide one`() {
        assertEquals("https://oauth.ppvservices.st/auth/callback", OAuthProvider.CALLBACK_URI)
        assertEquals("android", OAuthProvider.PLATFORM)
    }
}