package st.ppvs.android.di

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import st.ppvs.android.BuildConfig
import st.ppvs.android.data.update.GitHubReleaseApi
import java.util.concurrent.TimeUnit
import javax.inject.Named
import javax.inject.Singleton

/**
 * Update-check bindings: a dedicated GitHub OkHttp client (no domain-failover
 * or session-auth interceptors — those belong to the ppv.st API), a Retrofit
 * over `https://api.github.com/`, and the releases service.
 *
 * The repo is public, so no token is required; [BuildConfig.GITHUB_TOKEN]
 * (from the PPVS_GITHUB_TOKEN env / keystore.properties) is attached when
 * present so the mechanism keeps working if the repo ever goes private.
 */
@Module
@InstallIn(SingletonComponent::class)
object UpdateModule {

    /** GitHub release source for this app's builds. */
    const val OWNER = "Jashier13"
    const val REPO = "ppv-st-android"

    private const val GITHUB_API_BASE = "https://api.github.com/"

    @Provides
    @Singleton
    @Named("github")
    fun provideGithubOkHttp(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            val builder = chain.request().newBuilder()
                .header("Accept", "application/vnd.github+json")
                .header("X-GitHub-Api-Version", "2022-11-28")
            if (BuildConfig.GITHUB_TOKEN.isNotBlank()) {
                builder.header("Authorization", "Bearer ${BuildConfig.GITHUB_TOKEN}")
            }
            chain.proceed(builder.build())
        }
        .build()

    @Provides
    @Singleton
    @Named("github")
    fun provideGithubRetrofit(
        @Named("github") client: OkHttpClient,
        json: Json,
    ): Retrofit = Retrofit.Builder()
        .baseUrl(GITHUB_API_BASE)
        .client(client)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()

    @Provides
    @Singleton
    fun provideGithubReleaseApi(@Named("github") retrofit: Retrofit): GitHubReleaseApi =
        retrofit.create(GitHubReleaseApi::class.java)
}