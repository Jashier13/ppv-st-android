package st.ppvs.android.di

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.Retrofit
import st.ppvs.android.data.api.StreamsApi
import st.ppvs.android.data.api.UserApi
import st.ppvs.android.data.api.VodApi
import st.ppvs.android.data.auth.AuthInterceptor
import st.ppvs.android.data.auth.SessionStore
import st.ppvs.android.data.failover.DomainFailoverInterceptor
import st.ppvs.android.data.failover.MirrorDirectory
import java.util.concurrent.TimeUnit
import javax.inject.Named
import javax.inject.Singleton

/**
 * Network bindings: one OkHttp client with the domain-failover interceptor,
 * Retrofit over kotlinx.serialization, and the mirror kill-switch directory
 * (fetched on its own plain client to avoid recursive failover).
 */
@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    private const val BASE_URL = "https://api.ppv.st/"

    @Provides
    @Singleton
    @Named("plain")
    fun providePlainOkHttp(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    @Provides
    @Singleton
    fun provideMirrorDirectory(@Named("plain") client: OkHttpClient): MirrorDirectory =
        MirrorDirectory(client)

    @Provides
    @Singleton
    fun provideOkHttp(
        directory: MirrorDirectory,
        sessionStore: SessionStore,
    ): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .addInterceptor(DomainFailoverInterceptor(hostsProvider = directory::apiHosts))
        // Phase 7: attach the `Auth` session header when logged in (the
        // site's own mechanism). Innermost so failover retries keep it.
        .addInterceptor(AuthInterceptor(sessionStore))
        .addInterceptor(
            HttpLoggingInterceptor().apply {
                level = HttpLoggingInterceptor.Level.BASIC
            }
        )
        .build()

    @Provides
    @Singleton
    fun provideRetrofit(client: OkHttpClient, json: Json): Retrofit = Retrofit.Builder()
        .baseUrl(BASE_URL)
        .client(client)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()

    @Provides
    @Singleton
    fun provideStreamsApi(retrofit: Retrofit): StreamsApi = retrofit.create(StreamsApi::class.java)

    @Provides
    @Singleton
    fun provideVodApi(retrofit: Retrofit): VodApi = retrofit.create(VodApi::class.java)

    @Provides
    @Singleton
    fun provideUserApi(retrofit: Retrofit): UserApi = retrofit.create(UserApi::class.java)
}