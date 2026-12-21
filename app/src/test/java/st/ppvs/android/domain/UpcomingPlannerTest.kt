package st.ppvs.android.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class UpcomingPlannerTest {

    private val now = 1_700_000_000_000L
    private val nowSec = now / 1000

    private fun stream(id: Long, startsAt: Long = 0, alwaysLive: Boolean = false) =
        Stream(id = id, name = "Stream $id", startsAt = startsAt, alwaysLive = alwaysLive)

    private fun categories(vararg streams: Stream) =
        listOf(StreamCategory(category = "Cat", id = 1, streams = streams.toList()))

    @Test
    fun `soonest first within 24h`() {
        val result = UpcomingPlanner.plan(
            categories = categories(
                stream(1, startsAt = nowSec + 3600 * 3),
                stream(2, startsAt = nowSec + 60),
                stream(3, startsAt = nowSec + 3600 * 10),
            ),
            nowMillis = now,
        )
        assertEquals(listOf(2L, 1L, 3L), result.map { it.id })
    }

    @Test
    fun `live, always-live, ended and beyond-window excluded`() {
        val result = UpcomingPlanner.plan(
            categories = categories(
                stream(1, startsAt = nowSec - 60), // live
                stream(2, alwaysLive = true), // 24/7
                stream(3, startsAt = nowSec + 3600 * 25), // > 24h
                stream(4, startsAt = nowSec + 120),
            ),
            nowMillis = now,
        )
        assertEquals(listOf(4L), result.map { it.id })
    }
}
