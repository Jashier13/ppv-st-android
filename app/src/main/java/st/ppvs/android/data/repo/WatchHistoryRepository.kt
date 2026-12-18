package st.ppvs.android.data.repo

import kotlinx.coroutines.flow.Flow
import st.ppvs.android.data.db.WatchHistoryDao
import st.ppvs.android.data.db.WatchHistoryEntity
import st.ppvs.android.domain.Stream
import javax.inject.Inject
import javax.inject.Singleton

/**
 * "Recently watched" streams — the Home screen's continue-watching row.
 * Purely local (like [FavoritesRepository]): the player records a snapshot
 * on every successful load, newest first; [clear] is the settings-free
 * "Clear" action on the row header.
 */
@Singleton
class WatchHistoryRepository @Inject constructor(
    private val dao: WatchHistoryDao,
) {

    /** Most recent [limit] entries, newest first. */
    fun observeRecent(limit: Int = RECENT_LIMIT): Flow<List<WatchHistoryEntity>> =
        dao.observeRecent(limit)

    /** Records (or refreshes) [stream] as watched now — snapshot for offline rendering. */
    suspend fun record(stream: Stream) {
        dao.upsert(
            WatchHistoryEntity(
                streamId = stream.id,
                name = stream.name,
                poster = stream.poster,
                tag = stream.tag,
                lastWatchedAt = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun clear() = dao.clear()

    companion object {
        /** Rows the Home "Recently watched" row shows. */
        const val RECENT_LIMIT = 12
    }
}