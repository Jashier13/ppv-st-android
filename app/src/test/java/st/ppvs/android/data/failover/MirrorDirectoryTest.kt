package st.ppvs.android.data.failover

import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Remote kill-switch for the mirror list: remote list replaces the bundled
 * one on success (empty remote list = mirrors disabled), bundled fallback on
 * failure.
 */
class MirrorDirectoryTest {

    private val client = OkHttpClient()

    @Test
    fun `bundled fallback is used before any refresh`() {
        val directory = MirrorDirectory(client)
        assertEquals(MirrorDirectory.BUNDLED_MIRRORS, directory.mirrors())
        assertTrue(directory.apiHosts().contains("api.ppv.tj"))
    }

    @Test
    fun `refresh applies a remote JSON mirror list`() = runTest {
        val server = MockWebServer().apply {
            enqueue(
                MockResponse.Builder()
                    .body("""["ppv.tj","ppv.rw","ppv.zz"]""")
                    .build()
            )
            start()
        }
        try {
            val directory = MirrorDirectory(client, remoteUrl = server.url("/").toString())
            directory.refresh()
            assertEquals(listOf("ppv.tj", "ppv.rw", "ppv.zz"), directory.mirrors())
            assertTrue(directory.apiHosts().contains("api.ppv.zz"))
            assertFalse(directory.apiHosts().contains("api.ppv.ms")) // bundled list replaced
        } finally {
            server.close()
        }
    }

    @Test
    fun `empty remote list acts as a kill-switch`() = runTest {
        val server = MockWebServer().apply {
            enqueue(MockResponse.Builder().body("[]").build())
            start()
        }
        try {
            val directory = MirrorDirectory(client, remoteUrl = server.url("/").toString())
            directory.refresh()
            assertTrue(directory.mirrors().isEmpty())
            assertEquals(listOf("api.ppv.st", "api.ppv.cx"), directory.apiHosts())
        } finally {
            server.close()
        }
    }

    @Test
    fun `refresh scrapes mirror domains out of the HTML page`() = runTest {
        val html = """
            <html><body>
            <a href="https://ppv.tj/">ppv.tj</a>
            <a href="https://ppvs.pk/">ppvs.pk</a>
            <a href="https://api.ppv.rw/">api.ppv.rw</a>
            <a href="https://example.com/">not a mirror</a>
            </body></html>
        """.trimIndent()
        val server = MockWebServer().apply {
            enqueue(MockResponse.Builder().body(html).build())
            start()
        }
        try {
            val directory = MirrorDirectory(client, remoteUrl = server.url("/").toString())
            directory.refresh()
            assertEquals(listOf("ppv.tj", "ppvs.pk", "ppv.rw"), directory.mirrors())
        } finally {
            server.close()
        }
    }

    @Test
    fun `failed refresh keeps the bundled list`() = runTest {
        val server = MockWebServer().apply {
            enqueue(MockResponse.Builder().code(500).body("boom").build())
            start()
        }
        try {
            val directory = MirrorDirectory(client, remoteUrl = server.url("/").toString())
            directory.refresh() // must not throw
            assertEquals(MirrorDirectory.BUNDLED_MIRRORS, directory.mirrors())
        } finally {
            server.close()
        }
    }

    @Test
    fun `parseMirrors drops primaries and duplicates`() {
        val parsed = MirrorDirectory.parseMirrors(
            """["api.ppv.st","ppv.st","ppv.tj","ppv.tj","ppvs.pk","ppv.cx"]"""
        )
        assertEquals(listOf("ppv.tj", "ppvs.pk"), parsed)
    }
}