package st.ppvs.android.domain

/**
 * "Starting soon" row on Home: streams from the current schedule that start
 * within [windowHours] of now, soonest first. Pure logic, no Android deps —
 * the schedule already carries `starts_at`/`ends_at`; this only selects and
 * orders. Live and always-live streams are excluded (they have their own
 * Live Now hero row).
 */
object UpcomingPlanner {

    fun plan(
        categories: List<StreamCategory>,
        nowMillis: Long,
        windowHours: Long = 24,
    ): List<Stream> {
        val now = nowMillis / 1000
        val horizon = now + windowHours * 3600
        return categories
            .flatMap { it.streams }
            .filter { it.hasKnownStart && it.startsAt in (now + 1)..horizon }
            .distinctBy { it.id }
            .sortedBy { it.startsAt }
    }
}
