package st.ppvs.android.data.api

import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query
import st.ppvs.android.domain.RequestResponse
import st.ppvs.android.domain.ScheduleResponse
import st.ppvs.android.domain.StreamDetailResponse
import st.ppvs.android.domain.StreamRequest
import st.ppvs.android.domain.UserSearchResponse
import st.ppvs.android.domain.VodDetailResponse
import st.ppvs.android.domain.VodsResponse

/**
 * Retrofit services for the ppv.st API. Base URL is `https://api.ppv.st/`;
 * [st.ppvs.android.data.failover.DomainFailoverInterceptor] rewrites the host
 * across `api.ppv.cx` and mirror domains on failure, so paths stay relative.
 */
interface StreamsApi {

    /** Full schedule — one call returns the whole site (~115 KB). */
    @GET("api/streams")
    suspend fun schedule(): ScheduleResponse

    /** Richer record for one stream: sources[], substreams[], vip/auth flags. */
    @GET("api/streams/{id}")
    suspend fun detail(@Path("id") id: Long): StreamDetailResponse

    /**
     * Stream/event request (Phase 6, the site's `/request`). Auth-gated on
     * the server side today — the app surfaces that gracefully and offers the
     * on-site page (Custom Tab). The kotlinx-serialization body is string
     * backed, so the failover interceptor's re-`proceed` retries stay safe.
     */
    @POST("api/streams/request")
    suspend fun requestStream(@Body body: StreamRequest): RequestResponse
}

interface VodApi {
    @GET("api/vods")
    suspend fun vods(): VodsResponse

    /** One VOD's playable source + recommended list (`data.source.type: "playlist"` = HLS). */
    @GET("api/vods/{id}")
    suspend fun detail(@Path("id") id: Long): VodDetailResponse
}

interface UserApi {
    @GET("api/user/search")
    suspend fun search(
        @Query("query") query: String,
        @Query("page") page: Int = 1,
    ): UserSearchResponse
}