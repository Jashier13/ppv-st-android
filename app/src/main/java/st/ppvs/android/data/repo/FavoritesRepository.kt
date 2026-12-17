package st.ppvs.android.data.repo

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import st.ppvs.android.data.db.FavoriteStreamDao
import st.ppvs.android.data.db.FavoriteStreamEntity
import st.ppvs.android.domain.Stream
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Followed ("favorite") streams. Purely local — the schedule API has no
 * follow endpoint, so favorites are a client-side Room table. [toggle]
 * snapshots name/poster/tag at follow time so the favorites list renders
 * even when the stream is offline or gone from the schedule.
 */
@Singleton
class FavoritesRepository @Inject constructor(
    private val dao: FavoriteStreamDao,
) {

    /** Full favorite rows, newest first. */
    fun observe(): Flow<List<FavoriteStreamEntity>> = dao.observeAll()

    /** Favorited stream ids — used to tint card hearts. */
    fun observeIds(): Flow<Set<Long>> = dao.observeIds().map { it.toSet() }

    suspend fun isFavorite(streamId: Long): Boolean = dao.exists(streamId)

    /**
     * Adds or removes [stream]; returns the new favorite state
     * (true = now followed).
     */
    suspend fun toggle(stream: Stream): Boolean {
        return if (dao.exists(stream.id)) {
            dao.delete(stream.id)
            false
        } else {
            dao.upsert(
                FavoriteStreamEntity(
                    streamId = stream.id,
                    name = stream.name,
                    poster = stream.poster,
                    tag = stream.tag,
                    addedAt = System.currentTimeMillis(),
                ),
            )
            true
        }
    }

    suspend fun remove(streamId: Long) = dao.delete(streamId)
}