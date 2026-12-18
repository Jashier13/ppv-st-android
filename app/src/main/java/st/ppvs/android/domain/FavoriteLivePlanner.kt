package st.ppvs.android.domain

/**
 * "Followed stream went live" planning (pure logic, no Android deps).
 *
 * Complements [StreamReminderPlanner]: that one fires *before* a scheduled
 * start; this one fires *when a favorite is airing now* — including
 * always-live favorites, which have no `starts_at` and would never get a
 * reminder. The scheduler diffs the result against the previously notified
 * id set, so a stream notifies once per live episode (re-arming after it
 * goes offline and returns).
 *
 * Liveness mirrors [st.ppvs.android.ui.home.HomeScreen.isLiveNow]:
 * always-live, or started and not yet ended.
 */
object FavoriteLivePlanner {

    /** One favorite that is airing now. */
    data class LiveFavorite(
        val streamId: Long,
        val name: String,
    )

    /**
     * Favorites from [favoriteIds] that appear in [categories] and are live
     * at [nowMillis]. Duplicate schedule entries collapse to one notification.
     */
    fun plan(
        favoriteIds: Set<Long>,
        categories: List<StreamCategory>,
        nowMillis: Long,
    ): List<LiveFavorite> {
        if (favoriteIds.isEmpty()) return emptyList()
        val now = nowMillis / 1000
        return categories
            .flatMap { it.streams }
            .filter { it.id in favoriteIds }
            .filter { stream ->
                stream.alwaysLive ||
                    (stream.hasKnownStart &&
                        stream.startsAt <= now &&
                        !(stream.endsAt > 0 && now >= stream.endsAt))
            }
            .distinctBy { it.id }
            .map { LiveFavorite(it.id, it.name) }
    }
}