package st.ppvs.android.data.failover

import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.SocketEffect
import okhttp3.OkHttpClient
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import retrofit2.Retrofit
import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import st.ppvs.android.data.api.StreamsApi
import java.util.concurrent.TimeUnit

/**
 * Failover behavior: a dead first host must be retried on the next candidate,
 * with the original path/query preserved.
 */
class DomainFailoverInterceptorTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `retries onto the second host when the first drops the connection`() = runTest {
        val dead = MockWebServer().apply {
            // Close the socket as soon as the request arrives → IOException client-side.
            enqueue(MockResponse.Builder().onRequestStart(SocketEffect.CloseSocket()).build())
            start()
        }
        val alive = MockWebServer().apply {
            enqueue(
                MockResponse.Builder()
                    .body("""{"success":true,"timestamp":1,"streams":[]}""")
                    .build()
            )
            start()
        }

        try {
            val hosts = listOf(
                "${dead.hostName}:${dead.port}",
                "${alive.hostName}:${alive.port}",
            )
            val client = OkHttpClient.Builder()
                .addInterceptor(DomainFailoverInterceptor(hostsProvider = { hosts }))
                .callTimeout(10, TimeUnit.SECONDS)
                .build()
            // Base URL host is irrelevant — the interceptor retargets every attempt.
            val api = Retrofit.Builder()
                .baseUrl("http://api.ppv.st/")
                .client(client)
                .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
                .build()
                .create(StreamsApi::class.java)

            val response = api.schedule()
            assertTrue(response.success)

            val recorded = alive.takeRequest(5, TimeUnit.SECONDS)
            assertEquals("/api/streams", recorded?.url?.encodedPath)
            assertEquals(1, dead.requestCount) // dead server saw exactly the failed attempt
        } finally {
            dead.close()
            alive.close()
        }
    }

    @Test
    fun `5xx on one host falls through to the next`() = runTest {
        val broken = MockWebServer().apply {
            enqueue(MockResponse.Builder().code(503).body("nope").build())
            start()
        }
        val alive = MockWebServer().apply {
            enqueue(MockResponse.Builder().body("""{"success":true,"timestamp":2,"streams":[]}""").build())
            start()
        }

        try {
            val hosts = listOf("${broken.hostName}:${broken.port}", "${alive.hostName}:${alive.port}")
            val client = OkHttpClient.Builder()
                .addInterceptor(DomainFailoverInterceptor(hostsProvider = { hosts }))
                .build()
            val api = Retrofit.Builder()
                .baseUrl("http://api.ppv.st/")
                .client(client)
                .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
                .build()
                .create(StreamsApi::class.java)

            assertTrue(api.schedule().success)
            assertEquals(1, broken.requestCount)
            assertEquals(1, alive.requestCount)
        } finally {
            broken.close()
            alive.close()
        }
    }

    @Test
    fun `all hosts failing throws the last IO error`() {
        val dead = MockWebServer().apply {
            enqueue(MockResponse.Builder().onRequestStart(SocketEffect.CloseSocket()).build())
            enqueue(MockResponse.Builder().onRequestStart(SocketEffect.CloseSocket()).build())
            start()
        }
        try {
            val hosts = listOf("${dead.hostName}:${dead.port}")
            val client = OkHttpClient.Builder()
                .addInterceptor(DomainFailoverInterceptor(hostsProvider = { hosts }))
                .build()
            val api = Retrofit.Builder()
                .baseUrl("http://api.ppv.st/")
                .client(client)
                .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
                .build()
                .create(StreamsApi::class.java)

            assertThrows(Exception::class.java) {
                kotlinx.coroutines.runBlocking { api.schedule() }
            }
        } finally {
            dead.close()
        }
    }

    @Test
    fun `host list order follows the directory`() {
        val directory = MirrorDirectory(OkHttpClient())
        val hosts = directory.apiHosts()
        assertEquals("api.ppv.st", hosts[0])
        assertEquals("api.ppv.cx", hosts[1])
        assertTrue(hosts.contains("api.ppv.tj"))
        assertTrue(hosts.contains("api.ppvs.pk"))
        assertFalse(hosts.contains("ppv.st"))
    }
}