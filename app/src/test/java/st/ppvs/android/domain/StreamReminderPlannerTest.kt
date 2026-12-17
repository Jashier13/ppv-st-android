package st.ppvs.android.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Stream-start reminder planning: fire-time math, the always-live /
 * unknown-start / already-started filters, id dedup and fire-time ordering.
 */
class StreamReminderPlannerTest {

    private val now = 1_700_000_000_000L // fixed anchor; starts_at values below are unix seconds
    private val lead = 15 * 60 * 1000L

    private fun stream(
        id: Long,
        startsAt: Long,
        alwaysLive: Boolean = false,
        name: String = "Stream $id",
    ) = Stream(
        id = id,
        name = name,
        startsAt = startsAt,
        alwaysLive = alwaysLive,
    )

    private fun category(vararg streams: Stream) =
        StreamCategory(category = "Cat", id = 1, streams = streams.toList())

    @Test
    fun `fires one lead-time before the start`() {
        val startsAt = (now + 60 * 60 * 1000L) / 1000 // starts in 1h
        val planned = StreamReminderPlanner.plan(
            listOf(category(stream(1, startsAt))),
            now,
            lead,
        )
        assertEquals(1, planned.size)
        assertEquals(1L, planned[0].streamId)
        assertEquals(startsAt * 1000L - lead, planned[0].fireAtMillis)
        assertEquals(startsAt, planned[0].startsAt)
    }

    @Test
    fun `skips always-live and unknown-start streams`() {
        val planned = StreamReminderPlanner.plan(
            listOf(
                category(
                    stream(1, now / 1000 + 3600, alwaysLive = true),
                    stream(2, 0), // starts_at == 0 → always-live/unknown
                    stream(3, -5), // negative → unknown
                ),
            ),
            now,
            lead,
        )
        assertTrue(planned.isEmpty())
    }

    @Test
    fun `skips streams whose fire time already passed`() {
        // Starts in 5 min → fire time (10 min out) is 5 min in the past.
        val soon = stream(1, (now + 5 * 60 * 1000L) / 1000)
        // Starts in 10 min → fire time is exactly now → excluded (strictly future).
        val exactly = stream(2, (now + lead) / 1000)
        val planned = StreamReminderPlanner.plan(listOf(category(soon, exactly)), now, lead)
        assertTrue(planned.isEmpty())
    }

    @Test
    fun `keeps streams that start after the lead window`() {
        val planned = StreamReminderPlanner.plan(
            listOf(category(stream(1, (now + lead + 1000) / 1000))),
            now,
            lead,
        )
        assertEquals(1, planned.size)
    }

    @Test
    fun `dedups by stream id and sorts by fire time`() {
        val early = stream(1, (now + 30 * 60 * 1000L) / 1000)
        val late = stream(2, (now + 90 * 60 * 1000L) / 1000)
        val planned = StreamReminderPlanner.plan(
            listOf(
                StreamCategory("A", 1, streams = listOf(early, late)),
                StreamCategory("B", 2, streams = listOf(early.copy(name = "dup"))), // same id, other category
            ),
            now,
            lead,
        )
        assertEquals(listOf(1L, 2L), planned.map { it.streamId })
        assertTrue(planned[0].fireAtMillis < planned[1].fireAtMillis)
    }
}