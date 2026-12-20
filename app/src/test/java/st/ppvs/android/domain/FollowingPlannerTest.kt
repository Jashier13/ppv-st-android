package st.ppvs.android.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class FollowingPlannerTest {

    private val now = 1_700_000_000_000L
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
    fun `live first, then upcoming by start, then ended`() {
        val result = FollowingPlanner.plan(
            favoriteIds = setOf(1L, 2L, 3L, 4L, 5L),
            categories = categories(
                stream(1, startsAt = nowSec + 3600), // upcoming (later)
                stream(2, startsAt = nowSec - 60, endsAt = nowSec + 3600), // live
                stream(3, alwaysLive = true), // live
                stream(4, startsAt = nowSec - 7200, endsAt = nowSec - 3600), // ended
                stream(5, startsAt = nowSec + 60), // upcoming (sooner)
            ),
            nowMillis = now,
        )
        // Within the live rank, startsAt ascending puts the always-live
        // entry (startsAt 0) ahead of the started one.
        assertEquals(listOf(3L, 2L, 5L, 1L, 4L), result.map { it.id })
    }

    @Test
    fun `non-favorites excluded and duplicates collapse`() {
        val result = FollowingPlanner.plan(
            favoriteIds = setOf(1L),
            categories = categories(stream(1, alwaysLive = true), stream(2, alwaysLive = true), stream(1, alwaysLive = true)),
            nowMillis = now,
        )
        assertTrue(result.size == 1 && result.first().id == 1L)
    }

    @Test
    fun `empty favorites yields empty row`() {
        assertEquals(emptyList<Stream>(), FollowingPlanner.plan(emptySet(), categories(stream(1)), now))
    }
}
