package st.ppvs.android.data.auth

import okhttp3.Interceptor
import okhttp3.Response

/**
 * Attaches the session to API requests as the `Auth` header — the site's own
 * mechanism (its API helper reads `localStorage["session"]` into `Auth`).
 * No session → no header → the API answers "Authentication is required"
 * exactly as it does for logged-out web visitors.
 */
class AuthInterceptor(
    private val sessionStore: SessionStore,
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val session = sessionStore.currentSession() ?: return chain.proceed(request)
        return chain.proceed(
            request.newBuilder().header("Auth", session).build()
        )
    }
}