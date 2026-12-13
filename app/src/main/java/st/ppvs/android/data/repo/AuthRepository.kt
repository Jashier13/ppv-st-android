package st.ppvs.android.data.repo

import android.net.Uri
import kotlinx.coroutines.flow.StateFlow
import st.ppvs.android.data.api.AuthApi
import st.ppvs.android.data.auth.PendingOAuth
import st.ppvs.android.data.auth.SessionStore
import st.ppvs.android.domain.AuthUser
import st.ppvs.android.domain.OAuthProvider
import javax.inject.Inject
import javax.inject.Singleton

/** Outcome of parsing an OAuth callback URI. */
sealed interface OAuthCallbackParams {
    data class Code(val code: String, val state: String) : OAuthCallbackParams
    data class ProviderError(val reason: String) : OAuthCallbackParams
    data object Malformed : OAuthCallbackParams
}

/**
 * Auth facade (Phase 7): email flows, OAuth, session lifecycle.
 *
 * The session string + user record live in [SessionStore]; every successful
 * login (email or OAuth) persists both, and [logout] clears them after the
 * server-side invalidation. [refreshState] re-probes `GET /api/auth/state`
 * and logs out when the server rejects the session — the same behaviour as
 * the site's auth store (which also re-probes on a 60s interval; the app
 * probes on app start and after resume-worthy actions instead).
 */
@Singleton
class AuthRepository @Inject constructor(
    private val api: AuthApi,
    private val sessionStore: SessionStore,
    private val pendingOAuth: PendingOAuth,
) {

    val user: StateFlow<AuthUser?> get() = sessionStore.user
    val session: StateFlow<String?> get() = sessionStore.session

    val isLoggedIn: Boolean get() = sessionStore.currentSession() != null

    /** Startup hook (called from the application scope). */
    suspend fun initialize() = sessionStore.initialize()

    // -- email flows ----------------------------------------------------------

    suspend fun login(login: String, password: String): AuthUser {
        val response = api.login(login, password)
        require(response.success && response.session != null) {
            response.error ?: "Login failed"
        }
        val user = response.state ?: AuthUser()
        sessionStore.save(response.session!!, user)
        return user
    }

    /** @return the server's confirmation message (e.g. "check your email"). */
    suspend fun register(
        username: String,
        email: String,
        password1: String,
        password2: String,
        turnstileToken: String,
    ): String {
        val response = api.register(username, email, password1, password2, turnstileToken)
        require(response.success) { response.error ?: "Registration failed" }
        return response.message ?: "Account created"
    }

    suspend fun recover(email: String, turnstileToken: String) {
        val response = api.recover(email, turnstileToken)
        require(response.success) { response.error ?: "Recovery failed" }
    }

    suspend fun recoverReset(code: String, password: String) {
        val response = api.recoverReset(code, password)
        require(response.success) { response.error ?: "Reset failed" }
    }

    suspend fun verifyEmail(email: String, turnstileToken: String) {
        val response = api.verifyEmail(email, turnstileToken)
        require(response.success) { response.error ?: "Verification failed" }
    }

    suspend fun verifyCode(code: String) {
        val response = api.verifyCode(code)
        require(response.success) { response.error ?: "Verification failed" }
    }

    /**
     * Server-side logout, then local clear. The server call is best-effort:
     * a dead network must not strand the user in a logged-in UI.
     */
    suspend fun logout() {
        runCatching { api.logout() }
        sessionStore.clear()
    }

    /**
     * Re-probe the session. Returns the refreshed user, or null when the
     * server rejected the session (which also clears local state).
     */
    suspend fun refreshState(): AuthUser? {
        if (!isLoggedIn) return null
        return runCatching { api.state() }.getOrNull()?.let { response ->
            if (response.success && response.state != null) {
                sessionStore.updateUser(response.state)
                response.state
            } else {
                sessionStore.clear()
                null
            }
        }
    }

    // -- OAuth ------------------------------------------------------------------

    /** Build + persist the authorize URL for [provider] (nonce stored). */
    suspend fun authorizeUrl(provider: OAuthProvider): String {
        val nonce = pendingOAuth.begin(provider.id)
        return provider.authorizeUrl(state = nonce)
    }

    /**
     * Complete an OAuth login. [uri] is the callback the provider redirected
     * to (App Link or custom-scheme). Validates the pending nonce, exchanges
     * the code at `POST /api/auth/callback` and persists the session.
     */
    suspend fun completeOAuth(uri: Uri): AuthUser {
        val params = parseCallback(uri)
        val (code, state) = when (params) {
            is OAuthCallbackParams.Code -> params.code to params.state
            is OAuthCallbackParams.ProviderError ->
                error("Provider returned \"${params.reason}\"")

            OAuthCallbackParams.Malformed -> error("missing code or state")
        }
        val pending = pendingOAuthProvider() ?: error("no pending login on this device")
        if (!pendingOAuth.validate(state, pending)) error("state mismatch")
        val response = api.oauthCallback(code, OAuthProvider.PLATFORM, OAuthProvider.CALLBACK_URI)
        require(response.success && response.session != null) {
            response.error ?: "OAuth login failed"
        }
        val user = response.state ?: AuthUser()
        sessionStore.save(response.session!!, user)
        return user
    }

    /** The provider id of the in-flight login (for callback validation). */
    suspend fun pendingOAuthProvider(): String? = pendingOAuth.currentProvider()

    companion object {
        /**
         * Parse a callback URI. Accepts the site's App Link
         * (`https://oauth.ppvservices.st/auth/callback?code&state`) and the
         * custom-scheme fallback (`ppvs://auth/callback?...`).
         */
        fun parseCallback(uri: Uri): OAuthCallbackParams {
            val isCallback =
                (uri.scheme == "https" && uri.host == "oauth.ppvservices.st" &&
                    uri.path == "/auth/callback") ||
                    (uri.scheme == "ppvs" && uri.host == "auth")
            if (!isCallback) return OAuthCallbackParams.Malformed
            uri.getQueryParameter("error")?.let {
                return OAuthCallbackParams.ProviderError(it)
            }
            val code = uri.getQueryParameter("code") ?: return OAuthCallbackParams.Malformed
            val state = uri.getQueryParameter("state") ?: return OAuthCallbackParams.Malformed
            return OAuthCallbackParams.Code(code, state)
        }
    }
}