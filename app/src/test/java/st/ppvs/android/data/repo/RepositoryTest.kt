package st.ppvs.android.data.repo

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import st.ppvs.android.data.api.StreamsApi
import st.ppvs.android.data.db.ChatMessageDao
import st.ppvs.android.data.db.ChatMessageEntity
import st.ppvs.android.data.db.ScheduleCacheDao
import st.ppvs.android.data.db.ScheduleCacheEntity
import st.ppvs.android.domain.ScheduleResponse
import st.ppvs.android.domain.StreamCategory
import io.mockk.coEvery
import io.mockk.mockk

/**
 * Repository logic against fake DAOs: cache round-trip, offline fallback and
 * chat history ordering.
 */
class RepositoryTest {

    private val json = Json { ignoreUnknownKeys = true }

    private class FakeScheduleDao : ScheduleCacheDao {
        var row: ScheduleCacheEntity? = null
        override fun observe(id: Int) = kotlinx.coroutines.flow.flowOf(row)
        override suspend fun get(id: Int) = row
        override suspend fun upsert(entity: ScheduleCacheEntity) { row = entity }
        override suspend fun clear() { row = null }
    }

    private class FakeChatDao : ChatMessageDao {
        val rows = mutableListOf<ChatMessageEntity>()
        override fun observeStream(streamId: Long) =
            kotlinx.coroutines.flow.flowOf(rows.filter { it.streamId == streamId }.sortedBy { it.timestamp })
        override suspend fun lastMessage(streamId: Long) =
            rows.filter { it.streamId == streamId }.maxByOrNull { it.timestamp }
        override suspend fun insertAll(messages: List<ChatMessageEntity>) { rows += messages }
        override suspend fun clearStream(streamId: Long) { rows.removeAll { it.streamId == streamId } }
    }

    private val scheduleJson = """
        {"success":true,"timestamp":5,"streams":[
          {"category":"Tennis","id":63,"always_live":false,"streams":[
            {"id":1,"name":"Tennis Channel","starts_at":0,"always_live":1,"viewers":"7","substreams":[]}
          ]}
        ]}
    """.trimIndent()

    @Test
    fun `findIdByUriName matches slug across categories, null on miss`() {
        val categories = listOf(
            StreamCategory(
                category = "NFL",
                streams = listOf(
                    st.ppvs.android.domain.Stream(id = 33732, uriName = "nfl/2026-12-19/chi-buf"),
                ),
            ),
            StreamCategory(
                category = "Channels",
                streams = listOf(
                    st.ppvs.android.domain.Stream(id = 18172, uriName = "nfl-network"),
                ),
            ),
        )
        assertEquals(33732L, StreamsRepository.findIdByUriName(categories, "nfl/2026-12-19/chi-buf"))
        assertEquals(18172L, StreamsRepository.findIdByUriName(categories, "nfl-network"))
        assertNull(StreamsRepository.findIdByUriName(categories, "nope"))
        assertNull(StreamsRepository.findIdByUriName(emptyList(), "nfl-network"))
    }

    @Test
    fun `refresh persists the raw payload and cached() reparses it`() = runTest {
        val dao = FakeScheduleDao()
        val api = mockk<StreamsApi>()
        coEvery { api.schedule() } returns json.decodeFromString(ScheduleResponse.serializer(), scheduleJson)
        val repo = StreamsRepository(api, dao, json)

        val refreshed = repo.refresh().getOrThrow()
        assertEquals(1, refreshed.categories.size)
        assertEquals(63, refreshed.categories[0].id)
        assertTrue(!refreshed.fromCache)

        val cached = repo.cached().first()
        assertEquals(63, cached?.categories?.first()?.id)
        assertTrue(cached!!.fromCache)
        assertEquals(7L, cached.categories[0].streams[0].viewers)
    }

    @Test
    fun `cached() is null before the first successful fetch`() = runTest {
        val repo = StreamsRepository(mockk(), FakeScheduleDao(), json)
        assertNull(repo.cached().first())
    }

    @Test
    fun `refresh surfaces API failure as Result failure without caching`() = runTest {
        val dao = FakeScheduleDao()
        val api = mockk<StreamsApi>()
        coEvery { api.schedule() } returns ScheduleResponse(success = false)
        val repo = StreamsRepository(api, dao, json)

        assertTrue(repo.refresh().isFailure)
        assertNull(dao.row)
    }

    @Test
    fun `chat repository stores per-stream history and exposes lastUuid`() = runTest {
        val dao = FakeChatDao()
        val repo = ChatRepository(dao)

        repo.append(
            listOf(
                ChatMessageEntity(uuid = "b", streamId = 1, username = "bob", text = "hi", timestamp = 2),
                ChatMessageEntity(uuid = "a", streamId = 1, username = "ann", text = "yo", timestamp = 1),
                ChatMessageEntity(uuid = "x", streamId = 2, username = "x", text = "other", timestamp = 3),
            )
        )

        val history = repo.history(1).first()
        assertEquals(listOf("ann", "bob"), history.map { it.username }) // ordered by timestamp
        assertEquals("b", repo.lastUuid(1))
        assertNull(repo.lastUuid(3))

        repo.clear(1)
        assertTrue(repo.history(1).first().isEmpty())
        assertEquals(1, dao.rows.size) // stream 2 untouched
    }
}