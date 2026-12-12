package st.ppvs.android.di

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import st.ppvs.android.data.analytics.AnalyticsReporter
import st.ppvs.android.data.analytics.PlausibleAnalytics
import javax.inject.Named
import javax.inject.Singleton

/**
 * Analytics DI (Phase 6). The reporter rides the **plain** OkHttp client:
 * the failover client retargets every request to the API host list, which
 * would rewrite the Plausible host away.
 */
@Module
@InstallIn(SingletonComponent::class)
object AnalyticsModule {

    @Provides
    @Singleton
    fun provideAnalyticsReporter(
        @Named("plain") client: OkHttpClient,
        json: Json,
    ): AnalyticsReporter = PlausibleAnalytics(client, json)
}