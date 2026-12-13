package st.ppvs.android.di

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import retrofit2.Retrofit
import st.ppvs.android.data.api.AuthApi
import st.ppvs.android.data.auth.KeystoreSessionCipher
import st.ppvs.android.data.auth.SessionCipher
import st.ppvs.android.data.auth.SessionStore
import javax.inject.Singleton

/**
 * Phase 7 auth bindings. The session header is attached by
 * [st.ppvs.android.data.auth.AuthInterceptor], added to the failover client
 * in [NetworkModule]; SessionStore/PendingOAuth are @Singleton @Inject
 * constructors and need no providers.
 */
@Module
@InstallIn(SingletonComponent::class)
object AuthModule {

    @Provides
    @Singleton
    fun provideAuthApi(retrofit: Retrofit): AuthApi = retrofit.create(AuthApi::class.java)

    /** Session encryption: Keystore AES-GCM on device (see [SessionCipher]). */
    @Provides
    @Singleton
    fun provideSessionCipher(): SessionCipher = KeystoreSessionCipher()
}