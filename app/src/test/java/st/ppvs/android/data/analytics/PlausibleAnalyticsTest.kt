package st.ppvs.android.data.analytics

import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.util.concurrent.TimeUnit

/**
 * Phase 6 — Plausible analytics reporter against MockWebServer3: the
 * master-switch gating, the events-API path/payload shape and the
 * fail-soft contract (server errors must never throw into the app).
 */
class PlausibleAnalyticsTest {

    private lateinit var server: MockWebServer
    private lateinit var reporter: PlausibleAnalytics

    @BeforeEach
    fun setUp() {
        server = MockWebServer()
        server.start()
        reporter = PlausibleAnalytics(
            client = OkHttpClient.Builder().callTimeout(5, TimeUnit.SECONDS).build(),
            json = kotlinx.serialization.json.Json,
            apiHost = server.url("/").toString().trimEnd('/'),
        )
    }

    @AfterEach
    fun tearDown() {
        server.close()
    }

    @Test
    fun `disabled reporter sends nothing`() {
        reporter.setEnabled(false)
        reporter.trackPageView("/android/home")
        reporter.trackPageView("/android/player/42")
        assertNull(server.takeRequest(300, TimeUnit.MILLISECONDS))
    }

    @Test
    fun `enabled reporter posts a pageview event to api events`() {
        reporter.setEnabled(true)
        server.enqueue(MockResponse.Builder().build())
        reporter.trackPageView("/android/player/42")

        val recorded = server.takeRequest(5, TimeUnit.SECONDS)
        assertNotNull(recorded)
        assertEquals("POST", recorded!!.method)
        assertTrue(recorded.url.encodedPath.endsWith("/api/events"))
        val body = recorded.body?.utf8().orEmpty()
        assertTrue(body.contains("\"name\":\"pageview\""))
        assertTrue(body.contains("\"url\":\"https://ppv.st/android/player/42\""))
        assertTrue(body.contains("\"domain\":\"ppv.st\""))
        assertTrue(body.contains("\"referrer\":\"ppv-st-android\""))
    }

    @Test
    fun `blank path defaults to the app home`() {
        reporter.setEnabled(true)
        server.enqueue(MockResponse.Builder().build())
        reporter.trackPageView("")
        val recorded = server.takeRequest(5, TimeUnit.SECONDS)
        assertNotNull(recorded)
        assertTrue(recorded!!.body?.utf8().orEmpty().contains("https://ppv.st/android/home"))
    }

    @Test
    fun `server errors are swallowed (fail-soft)`() {
        reporter.setEnabled(true)
        server.enqueue(MockResponse.Builder().code(500).build())
        reporter.trackPageView("/android/streams")
        // No exception escaping trackPageView is the assertion; drain the request.
        assertNotNull(server.takeRequest(5, TimeUnit.SECONDS))
    }
}