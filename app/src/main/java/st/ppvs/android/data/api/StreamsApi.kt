package st.ppvs.android.data.api

import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query
import st.ppvs.android.domain.ScheduleResponse
import st.ppvs.android.domain.StreamDetailResponse
import st.ppvs.android.domain.UserSearchResponse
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
}

interface VodApi {
    @GET("api/vods")
    suspend fun vods(): VodsResponse
}

interface UserApi {
    @GET("api/user/search")
    suspend fun search(
        @Query("query") query: String,
        @Query("page") page: Int = 1,
    ): UserSearchResponse
}