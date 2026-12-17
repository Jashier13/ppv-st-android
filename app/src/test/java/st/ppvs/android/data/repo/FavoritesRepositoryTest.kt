package st.ppvs.android.data.repo

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import st.ppvs.android.data.db.FavoriteStreamDao
import st.ppvs.android.data.db.FavoriteStreamEntity
import st.ppvs.android.domain.Stream

/**
 * FavoritesRepository against a fake DAO: toggle add/remove semantics,
 * snapshot fields, and the id-set flow.
 */
class FavoritesRepositoryTest {

    private class FakeFavoriteDao : FavoriteStreamDao {
        val rows = mutableListOf<FavoriteStreamEntity>()
        // Stable sort over reversed insertion order: equal addedAt (same ms)
        // keeps the newest insert first, mirroring a real DESC index scan.
        override fun observeAll() =
            kotlinx.coroutines.flow.flowOf(rows.asReversed().sortedByDescending { it.addedAt })
        override fun observeIds() = kotlinx.coroutines.flow.flowOf(rows.map { it.streamId })
        override suspend fun exists(streamId: Long) = rows.any { it.streamId == streamId }
        override suspend fun upsert(entity: FavoriteStreamEntity) {
            rows.removeAll { it.streamId == entity.streamId }
            rows += entity
        }
        override suspend fun delete(streamId: Long) { rows.removeAll { it.streamId == streamId } }
    }

    private val stream = Stream(
        id = 42L,
        name = "Fight Night",
        poster = "https://cdn.example/p.jpg",
        tag = "Boxing",
    )

    @Test
    fun `toggle follows then unfollows, snapshotting name and poster`() = runTest {
        val dao = FakeFavoriteDao()
        val repo = FavoritesRepository(dao)

        assertTrue(repo.toggle(stream))
        assertEquals(1, dao.rows.size)
        val row = dao.rows.single()
        assertEquals(42L, row.streamId)
        assertEquals("Fight Night", row.name)
        assertEquals("https://cdn.example/p.jpg", row.poster)
        assertEquals("Boxing", row.tag)
        assertTrue(row.addedAt > 0)

        assertFalse(repo.toggle(stream)) // second toggle removes
        assertTrue(dao.rows.isEmpty())
        assertFalse(repo.isFavorite(42L))
    }

    @Test
    fun `observeIds reflects the followed set`() = runTest {
        val repo = FavoritesRepository(FakeFavoriteDao())
        assertEquals(emptySet<Long>(), repo.observeIds().first())

        repo.toggle(stream)
        repo.toggle(stream.copy(id = 7L, name = "Other"))
        assertEquals(setOf(42L, 7L), repo.observeIds().first())

        repo.remove(42L)
        assertEquals(setOf(7L), repo.observeIds().first())
    }

    @Test
    fun `observe lists favorites newest first`() = runTest {
        val dao = FakeFavoriteDao()
        val repo = FavoritesRepository(dao)
        repo.toggle(stream.copy(id = 1L, name = "Old"))
        repo.toggle(stream.copy(id = 2L, name = "New"))

        val listed = repo.observe().first()
        assertEquals(listOf(2L, 1L), listed.map { it.streamId })
        // Sanity: the map-based id flow agrees with the row flow.
        assertEquals(listed.map { it.streamId }.toSet(), repo.observeIds().first())
    }
}