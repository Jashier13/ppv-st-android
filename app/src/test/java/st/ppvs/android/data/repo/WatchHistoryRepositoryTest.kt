package st.ppvs.android.data.repo

import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import st.ppvs.android.data.db.WatchHistoryDao
import st.ppvs.android.data.db.WatchHistoryEntity
import st.ppvs.android.domain.Stream

/** Watch-history recording snapshots the stream and delegates the row ops. */
class WatchHistoryRepositoryTest {

    private val dao = mockk<WatchHistoryDao>(relaxed = true)
    private val repository = WatchHistoryRepository(dao)

    @Test
    fun `record snapshots id name poster and tag`() = kotlinx.coroutines.test.runTest {
        repository.record(
            Stream(id = 7L, name = "NFL", poster = "p.jpg", tag = "Football"),
        )
        coVerify {
            dao.upsert(
                match {
                    it.streamId == 7L && it.name == "NFL" &&
                        it.poster == "p.jpg" && it.tag == "Football" &&
                        it.lastWatchedAt > 0
                },
            )
        }
    }

    @Test
    fun `observeRecent forwards the limit`() = kotlinx.coroutines.test.runTest {
        val entries = listOf(WatchHistoryEntity(1L, "A", lastWatchedAt = 2L))
        every { dao.observeRecent(5) } returns flowOf(entries)
        assertEquals(entries, repository.observeRecent(5).first())
    }

    @Test
    fun `clear delegates to the dao`() = kotlinx.coroutines.test.runTest {
        repository.clear()
        coVerify(exactly = 1) { dao.clear() }
    }
}