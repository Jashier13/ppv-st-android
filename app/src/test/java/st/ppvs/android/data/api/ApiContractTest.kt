package st.ppvs.android.data.api

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import retrofit2.Retrofit
import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import okhttp3.MediaType.Companion.toMediaType
import st.ppvs.android.domain.BoolLikeSerializer
import st.ppvs.android.domain.ViewersSerializer
import java.util.concurrent.TimeUnit

/**
 * Contract tests against recorded fixtures (MockWebServer3): schedule parse,
 * detail parse, VOD parse, user search, and tolerant `viewers`/`always_live`
 * parsing for the API's known quirks.
 */
class ApiContractTest {

    private lateinit var server: MockWebServer
    private lateinit var api: StreamsApi
    private lateinit var vodApi: VodApi
    private lateinit var userApi: UserApi

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    @BeforeEach
    fun setUp() {
        server = MockWebServer()
        server.start()
        val client = OkHttpClient.Builder()
            .callTimeout(10, TimeUnit.SECONDS)
            .build()
        val retrofit = Retrofit.Builder()
            .baseUrl(server.url("/"))
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
        api = retrofit.create(StreamsApi::class.java)
        vodApi = retrofit.create(VodApi::class.java)
        userApi = retrofit.create(UserApi::class.java)
    }

    @AfterEach
    fun tearDown() {
        server.close()
    }

    private fun fixture(name: String): String =
        javaClass.getResourceAsStream("/fixtures/$name")!!.bufferedReader().readText()

    private fun enqueue(name: String) {
        server.enqueue(MockResponse.Builder().body(fixture(name)).build())
    }

    // -- GET /api/streams ---------------------------------------------------

    @Test
    fun `schedule parses categories, ids and always_live flags`() = runTest {
        enqueue("streams.json")
        val response = api.schedule()

        assertTrue(response.success)
        assertEquals(1796860510L, response.timestamp)
        assertEquals(listOf(26, 14), response.streams.map { it.id })
        assertEquals("American Football", response.streams[0].category)
        // Category-level flag is a real boolean...
        assertFalse(response.streams[0].alwaysLive)
        assertTrue(response.streams[1].alwaysLive)
        // ...stream-level flag arrives as 0/1 and is coerced.
        assertTrue(response.streams[0].streams[0].alwaysLive) // always_live: 1
        assertFalse(response.streams[0].streams[1].alwaysLive) // always_live: 0
    }

    @Test
    fun `schedule parses stream fields including substreams and colors`() = runTest {
        enqueue("streams.json")
        val nfl = api.schedule().streams[0].streams[0]

        assertEquals(18172L, nfl.id)
        assertEquals("NFL Network", nfl.name)
        assertEquals("HD | NFL Network (ESPN)", nfl.sourceTag)
        assertEquals("nfl-network", nfl.uriName)
        assertEquals("https://taifood-blog.asia/embed/nfl-network", nfl.iframe)
        assertEquals(listOf("#01326a", "#01326a"), nfl.colors)
        assertEquals(1, nfl.substreams.size)
        assertEquals("nfl-network-540p", nfl.substreams[0].uriName)
    }

    @Test
    fun `viewers is parsed from string in the list endpoint`() = runTest {
        enqueue("streams.json")
        val streams = api.schedule().streams[0].streams

        assertEquals(18L, streams[0].viewers) // "18" (string!)
        assertEquals(12400L, streams[1].viewers) // "12400"
    }

    @Test
    fun `starts_at zero means no countdown target`() = runTest {
        enqueue("streams.json")
        val streams = api.schedule().streams[0].streams

        assertFalse(streams[0].hasKnownStart) // starts_at == 0 → always-live/unknown
        assertTrue(streams[1].hasKnownStart)
        assertEquals(1797000000L, streams[1].startsAt)
    }

    // -- GET /api/streams/{id} ----------------------------------------------

    @Test
    fun `detail parses sources, substreams and int viewers`() = runTest {
        enqueue("stream_detail.json")
        val response = api.detail(18172)

        assertTrue(response.success)
        val detail = response.data ?: error("no data")
        assertEquals(18172L, detail.id)
        assertEquals(19L, detail.viewers) // int in the detail endpoint
        assertEquals("iframe", detail.sources[0].type)
        assertEquals("https://taifood-blog.asia/embed/nfl-network", detail.sources[0].data)
        assertTrue(detail.sources[0].isDefault)
        assertEquals(1, detail.substreams.size)
        assertEquals("https://taifood-blog.asia/embed/nfl-network-540p", detail.substreams[0].sources[0].data)
        assertEquals(26, detail.category)
        assertFalse(detail.vipStream)
        assertFalse(detail.auth)
        assertEquals("", detail.m3u8)
    }

    @Test
    fun `detail request hits the right path`() = runTest {
        enqueue("stream_detail.json")
        api.detail(18172)
        val recorded = server.takeRequest(5, TimeUnit.SECONDS)
        assertNotNull(recorded)
        assertEquals("/api/streams/18172", recorded!!.url.encodedPath)
    }

    // -- GET /api/vods -------------------------------------------------------

    @Test
    fun `vods parse grouped by category`() = runTest {
        enqueue("vods.json")
        val response = vodApi.vods()

        assertTrue(response.success)
        assertEquals(1, response.vods.size)
        assertEquals("Arm Wrestling", response.vods[0].category)
        val vod = response.vods[0].vods[0]
        assertEquals(76L, vod.id)
        assertEquals("East vs West 23: Germany", vod.name)
        assertEquals(5460L, vod.views)
        assertEquals(1776531600L, vod.eventDate)
    }

    // -- GET /api/user/search ------------------------------------------------

    @Test
    fun `user search parses results`() = runTest {
        enqueue("user_search.json")
        val response = userApi.search("stream", page = 1)

        assertTrue(response.success)
        assertEquals(listOf("streamfan", "moddude"), response.data.map { it.username })
        val recorded = server.takeRequest(5, TimeUnit.SECONDS)
        assertNotNull(recorded)
        assertEquals("stream", recorded!!.url.queryParameter("query"))
        assertEquals("1", recorded.url.queryParameter("page"))
    }

    // -- Tolerant serializers (unit level) -----------------------------------

    @Test
    fun `viewers serializer tolerates string, int, null and missing`() {
        assertEquals(18L, json.decodeFromString(ViewersHolder.serializer(), """{"viewers":"18"}""").viewers)
        assertEquals(19L, json.decodeFromString(ViewersHolder.serializer(), """{"viewers":19}""").viewers)
        assertEquals(null, json.decodeFromString(ViewersHolder.serializer(), """{"viewers":null}""").viewers)
        assertEquals(null, json.decodeFromString(ViewersHolder.serializer(), """{}""").viewers)
        assertEquals(null, json.decodeFromString(ViewersHolder.serializer(), """{"viewers":"n/a"}""").viewers)
    }

    @Test
    fun `bool-like serializer tolerates bool, int and string forms`() {
        assertTrue(json.decodeFromString(BoolHolder.serializer(), """{"flag":true}""").flag)
        assertTrue(json.decodeFromString(BoolHolder.serializer(), """{"flag":1}""").flag)
        assertTrue(json.decodeFromString(BoolHolder.serializer(), """{"flag":"1"}""").flag)
        assertFalse(json.decodeFromString(BoolHolder.serializer(), """{"flag":false}""").flag)
        assertFalse(json.decodeFromString(BoolHolder.serializer(), """{"flag":0}""").flag)
        assertFalse(json.decodeFromString(BoolHolder.serializer(), """{"flag":"0"}""").flag)
    }
}

@Serializable
private data class ViewersHolder(
    @Serializable(with = ViewersSerializer::class) val viewers: Long? = null,
)

@Serializable
private data class BoolHolder(
    @Serializable(with = BoolLikeSerializer::class) val flag: Boolean = false,
)