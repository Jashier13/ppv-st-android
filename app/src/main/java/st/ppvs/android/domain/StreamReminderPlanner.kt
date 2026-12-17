package st.ppvs.android.domain

/**
 * Stream-start reminder planning (pure logic, no Android deps).
 *
 * A reminder is worth scheduling only for streams that:
 * - have a known start time (`starts_at > 0`; 0 = always-live/unknown),
 * - are not flagged always-live,
 * - have a fire time (`starts_at - lead`) still in the future — a stream
 *   starting within the lead window gets no reminder (it's already "now").
 *
 * Duplicate stream ids (the schedule can list a stream under several
 * categories) collapse to one reminder; the list is sorted by fire time so
 * the first notification to go off is the earliest stream.
 */
object StreamReminderPlanner {

    /** One scheduled notification: fires [fireAtMillis] before [startsAt] (unix seconds). */
    data class PlannedReminder(
        val streamId: Long,
        val name: String,
        /** Unix seconds; carried into the worker for the already-started guard. */
        val startsAt: Long,
        val fireAtMillis: Long,
    )

    /**
     * Plans reminders for every upcoming scheduled stream in [categories].
     * [nowMillis] anchors the fire-time filter; [leadMillis] is how far ahead
     * of the start the notification should go off (15 min in the app).
     */
    fun plan(
        categories: List<StreamCategory>,
        nowMillis: Long,
        leadMillis: Long,
    ): List<PlannedReminder> = categories
        .flatMap { it.streams }
        .filter { it.hasKnownStart && !it.alwaysLive }
        .map { it to (it.startsAt * 1000L - leadMillis) }
        .filter { (_, fireAt) -> fireAt > nowMillis }
        .distinctBy { (stream, _) -> stream.id }
        .sortedBy { (_, fireAt) -> fireAt }
        .map { (stream, fireAt) ->
            PlannedReminder(
                streamId = stream.id,
                name = stream.name,
                startsAt = stream.startsAt,
                fireAtMillis = fireAt,
            )
        }
}