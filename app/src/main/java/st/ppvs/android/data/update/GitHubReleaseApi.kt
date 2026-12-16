package st.ppvs.android.data.update

import retrofit2.http.GET
import retrofit2.http.Path

/**
 * GitHub Releases service. Base URL is `https://api.github.com/` (a separate
 * Retrofit from the ppv.st API — see [st.ppvs.android.di.UpdateModule]), so
 * paths are absolute to the API root. `releases/latest` skips drafts and
 * prereleases, which is exactly the "newest stable build" we want to offer.
 */
interface GitHubReleaseApi {

    @GET("repos/{owner}/{repo}/releases/latest")
    suspend fun latest(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
    ): GitHubRelease
}