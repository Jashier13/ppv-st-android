package st.ppvs.android.domain

/**
 * "Following" row on Home: the user's favorited streams, from the current
 * schedule, ordered so the most actionable entries come first — live now,
 * then starting soonest, then everything else (ended or unscheduled).
 * Pure logic, no Android deps; liveness mirrors [FavoriteLivePlanner].
 */
object FollowingPlanner {

    fun plan(
        favoriteIds: Set<Long>,
        categories: List<StreamCategory>,
        nowMillis: Long,
    ): List<Stream> {
        if (favoriteIds.isEmpty()) return emptyList()
        val now = nowMillis / 1000
        fun rank(stream: Stream): Int = when {
            stream.alwaysLive || (stream.hasKnownStart && stream.startsAt <= now &&
                !(stream.endsAt > 0 && now >= stream.endsAt)) -> 0
            stream.hasKnownStart && stream.startsAt > now -> 1
            else -> 2
        }
        return categories
            .flatMap { it.streams }
            .filter { it.id in favoriteIds }
            .distinctBy { it.id }
            .sortedWith(compareBy<Stream>({ rank(it) }, { it.startsAt }))
    }
}
