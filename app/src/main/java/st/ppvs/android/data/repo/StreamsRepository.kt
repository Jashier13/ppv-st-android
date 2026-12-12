package st.ppvs.android.data.repo

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import st.ppvs.android.data.api.StreamsApi
import st.ppvs.android.data.db.ScheduleCacheDao
import st.ppvs.android.data.db.ScheduleCacheEntity
import st.ppvs.android.domain.RequestResponse
import st.ppvs.android.domain.ScheduleResponse
import st.ppvs.android.domain.StreamCategory
import st.ppvs.android.domain.StreamDetail
import st.ppvs.android.domain.StreamRequest
import kotlinx.serialization.json.Json
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** Parsed schedule plus provenance, so the UI can show "offline — cached" state. */
data class Schedule(
    val categories: List<StreamCategory>,
    val fetchedAt: Long,
    val fromCache: Boolean,
)

/**
 * Owns the schedule API client and the Room cache.
 * [refresh] fetches `/api/streams`, persists the raw payload and publishes it;
 * [cached] observes the Room cache for offline browse.
 */
@Singleton
class StreamsRepository @Inject constructor(
    private val api: StreamsApi,
    private val cacheDao: ScheduleCacheDao,
    private val json: Json,
) {

    suspend fun refresh(): Result<Schedule> = runCatching {
        val response = api.schedule()
        check(response.success) { "API reported success=false" }
        val fetchedAt = System.currentTimeMillis()
        cacheDao.upsert(
            ScheduleCacheEntity(
                payload = json.encodeToString(ScheduleResponse.serializer(), response),
                fetchedAt = fetchedAt,
            )
        )
        Schedule(categories = response.streams, fetchedAt = fetchedAt, fromCache = false)
    }

    /** Last good schedule from Room, parsed; null when nothing cached yet. */
    fun cached(): Flow<Schedule?> = cacheDao.observe().map { row ->
        row?.let { entity ->
            runCatching {
                val response = json.decodeFromString(ScheduleResponse.serializer(), entity.payload)
                Schedule(categories = response.streams, fetchedAt = entity.fetchedAt, fromCache = true)
            }.getOrNull()
        }
    }

    suspend fun cachedOnce(): Schedule? = cacheDao.get().let { row ->
        row?.let { entity ->
            runCatching {
                val response = json.decodeFromString(ScheduleResponse.serializer(), entity.payload)
                Schedule(categories = response.streams, fetchedAt = entity.fetchedAt, fromCache = true)
            }.getOrNull()
        }
    }

    /**
     * Stream/event request (Phase 6 — the site's `/request`). The endpoint is
     * auth-gated server-side today; the UI surfaces that gracefully and offers
     * the on-site page as a fallback.
     */
    suspend fun requestStream(request: StreamRequest): RequestResponse =
        api.requestStream(request)

    suspend fun detail(id: Long): Result<StreamDetail> = runCatching {
        val response = api.detail(id)
        check(response.success) { "API reported success=false" }
        val detail = response.data ?: error("Detail payload missing 'data'")
        detail
    }
}

/** Convenience for callers that only need "is this a transport failure". */
val Throwable.isTransportFailure: Boolean
    get() = this is IOException || cause is IOException