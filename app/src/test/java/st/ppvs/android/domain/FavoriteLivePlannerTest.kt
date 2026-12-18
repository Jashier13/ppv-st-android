package st.ppvs.android.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Favorite live-episode planning: only followed streams, only live ones
 * (always-live counts; started-and-not-ended counts; ended/not-started do
 * not), duplicates collapse.
 */
class FavoriteLivePlannerTest {

    private val now = 1_700_000_000_000L // fixed anchor
    private val nowSec = now / 1000

    private fun stream(
        id: Long,
        startsAt: Long = 0,
        endsAt: Long = 0,
        alwaysLive: Boolean = false,
    ) = Stream(id = id, name = "Stream $id", startsAt = startsAt, endsAt = endsAt, alwaysLive = alwaysLive)

    private fun categories(vararg streams: Stream) =
        listOf(StreamCategory(category = "Cat", id = 1, streams = streams.toList()))

    @Test
    fun `always-live favorite is live`() {
        val result = FavoriteLivePlanner.plan(
            favoriteIds = setOf(1L),
            categories = categories(stream(1, alwaysLive = true)),
            nowMillis = now,
        )
        assertEquals(listOf(FavoriteLivePlanner.LiveFavorite(1L, "Stream 1")), result)
    }

    @Test
    fun `started and not-ended favorite is live`() {
        val result = FavoriteLivePlanner.plan(
            favoriteIds = setOf(1L),
            categories = categories(stream(1, startsAt = nowSec - 600, endsAt = nowSec + 3600)),
            nowMillis = now,
        )
        assertEquals(listOf(1L), result.map { it.streamId })
    }

    @Test
    fun `ended and not-yet-started favorites are not live`() {
        val result = FavoriteLivePlanner.plan(
            favoriteIds = setOf(1L, 2L, 3L),
            categories = categories(
                stream(1, startsAt = nowSec - 7200, endsAt = nowSec - 600), // ended
                stream(2, startsAt = nowSec + 3600), // not started
                stream(3, startsAt = nowSec - 60), // live
            ),
            nowMillis = now,
        )
        assertEquals(listOf(3L), result.map { it.streamId })
    }

    @Test
    fun `non-favorite live streams are ignored`() {
        val result = FavoriteLivePlanner.plan(
            favoriteIds = setOf(9L),
            categories = categories(stream(1, alwaysLive = true), stream(2, alwaysLive = true)),
            nowMillis = now,
        )
        assertTrue(result.isEmpty())
    }

    @Test
    fun `duplicate schedule entries collapse to one notification`() {
        val result = FavoriteLivePlanner.plan(
            favoriteIds = setOf(1L),
            categories = categories(stream(1, alwaysLive = true), stream(1, alwaysLive = true)),
            nowMillis = now,
        )
        assertEquals(1, result.size)
    }

    @Test
    fun `empty favorites short-circuit`() {
        val result = FavoriteLivePlanner.plan(
            favoriteIds = emptySet(),
            categories = categories(stream(1, alwaysLive = true)),
            nowMillis = now,
        )
        assertTrue(result.isEmpty())
    }
}