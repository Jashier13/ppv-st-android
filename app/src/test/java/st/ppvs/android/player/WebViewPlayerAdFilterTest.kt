package st.ppvs.android.player

import android.graphics.Bitmap
import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import org.robolectric.RuntimeEnvironment
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.robolectric.annotation.Config
import org.robolectric.junit.jupiter.RobolectricExtension
import st.ppvs.android.adblock.AdFilterEngine
import st.ppvs.android.adblock.WorkManagerTestApp

/**
 * Phase-4 interception wiring: the player's WebViewClient must route
 * `shouldInterceptRequest` through the [AdFilterEngine] and return an empty
 * 204 response for blocked subresources, never block the main frame (the
 * embed document is API-provided and rotates), and run `performScript` from
 * `onPageStarted`.
 */
@ExtendWith(RobolectricExtension::class)
// WorkManagerTestApp bypasses the Hilt application (see its KDoc).
@Config(sdk = [36], application = WorkManagerTestApp::class)
class WebViewPlayerAdFilterTest {

    /** Records engine calls; blocks whatever URLs it is told to block. */
    private class FakeEngine(private val blocked: Set<String>) : AdFilterEngine {
        val intercepted = mutableListOf<Pair<String, String>>()
        var scripted: String? = null
        var setUps = 0

        override fun shouldIntercept(url: String, documentUrl: String): Boolean {
            intercepted += url to documentUrl
            return url in blocked
        }

        override fun performScript(webView: android.webkit.WebView?, url: String) {
            scripted = url
        }

        override fun setupWebView(webView: android.webkit.WebView) {
            setUps += 1
        }
    }

    private class FakeRequest(
        private val url: String,
        private val mainFrame: Boolean,
        private val headers: Map<String, String> = emptyMap(),
    ) : WebResourceRequest {
        override fun getUrl(): Uri = Uri.parse(url)
        override fun isForMainFrame(): Boolean = mainFrame
        override fun isRedirect(): Boolean = false
        override fun hasGesture(): Boolean = false
        override fun getMethod(): String = "GET"
        override fun getRequestHeaders(): Map<String, String> = headers
    }

    private fun player(blocked: Set<String> = emptySet()): Pair<WebViewPlayer, FakeEngine> {
        val context = RuntimeEnvironment.getApplication()
        val player = WebViewPlayer(context)
        val engine = FakeEngine(blocked)
        player.setAdFilter(engine)
        return player to engine
    }

    @Test
    fun `setAdFilter runs the engine's one-time WebView setup`() {
        val (player, engine) = player()
        assertEquals(1, engine.setUps)
        player.release()
    }

    @Test
    fun `blocked subresource gets an empty 204 response`() {
        val (player, engine) = player(blocked = setOf("https://ads.example/banner.png"))
        val response = player.webView.webViewClient.shouldInterceptRequest(
            player.webView,
            FakeRequest("https://ads.example/banner.png", mainFrame = false),
        )
        assertNotNull(response)
        assertEquals(204, response!!.statusCode)
        assertEquals(listOf("https://ads.example/banner.png" to "https://ads.example/banner.png"), engine.intercepted)
        player.release()
    }

    @Test
    fun `allowed subresource passes through (null response)`() {
        val (player, _) = player(blocked = emptySet())
        val response = player.webView.webViewClient.shouldInterceptRequest(
            player.webView,
            FakeRequest("https://embed.example/player.js", mainFrame = false),
        )
        assertNull(response)
        player.release()
    }

    @Test
    fun `main frame is never blocked even when the engine would block it`() {
        val (player, engine) = player(blocked = setOf("https://embed.example/embed/abc"))
        val response = player.webView.webViewClient.shouldInterceptRequest(
            player.webView,
            FakeRequest("https://embed.example/embed/abc", mainFrame = true),
        )
        assertNull(response)
        assertTrue(engine.intercepted.isEmpty()) // engine not even consulted
        player.release()
    }

    // -- QA-01: playback media bypasses the filter -------------------------

    @Test
    fun `HLS manifest request bypasses the filter even when the engine would block it`() {
        val url = "https://cdn.example/live/nfl/manifest.m3u8?token=abc"
        val (player, engine) = player(blocked = setOf(url))
        val response = player.webView.webViewClient.shouldInterceptRequest(
            player.webView,
            FakeRequest(url, mainFrame = false),
        )
        assertNull(response)
        assertTrue(engine.intercepted.isEmpty()) // engine not even consulted
        player.release()
    }

    @Test
    fun `media-element request (Sec-Fetch-Dest) bypasses the filter`() {
        val url = "https://cdn.example/live/segment-0001.ts"
        val (player, engine) = player(blocked = setOf(url))
        val response = player.webView.webViewClient.shouldInterceptRequest(
            player.webView,
            FakeRequest(url, mainFrame = false, headers = mapOf("Sec-Fetch-Dest" to "video")),
        )
        assertNull(response)
        assertTrue(engine.intercepted.isEmpty())
        player.release()
    }

    @Test
    fun `onPageStarted runs performScript with the page URL`() {
        val (player, engine) = player()
        player.webView.webViewClient.onPageStarted(
            player.webView,
            "https://embed.example/embed/abc",
            null as Bitmap?,
        )
        assertEquals("https://embed.example/embed/abc", engine.scripted)
        player.release()
    }

    @Test
    fun `no engine attached means no interception`() {
        val context = RuntimeEnvironment.getApplication()
        val player = WebViewPlayer(context)
        val response = player.webView.webViewClient.shouldInterceptRequest(
            player.webView,
            FakeRequest("https://ads.example/banner.png", mainFrame = false),
        )
        assertNull(response)
        player.release()
    }
}