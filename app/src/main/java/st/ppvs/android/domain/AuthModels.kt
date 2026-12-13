package st.ppvs.android.domain

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// ---------------------------------------------------------------------------
// Auth contract (Phase 7) — verified live against api.ppv.st on 2026-12-12
// and against the site's own JS bundle (auth store + auth pages).
//
// Wire facts:
//  - All auth POSTs are application/x-www-form-urlencoded (the site's API
//    helper builds URLSearchParams; JSON bodies are rejected with
//    "Missing parameters").
//  - An authenticated session is a plain string sent as the `Auth` header
//    (the site keeps it in localStorage["session"]).
//  - Login response: {success, session, state, error?, to?, message?}.
//  - GET /api/auth/state → {success, state} while valid, else
//    {success:false, message:"You have been logged out. …"}.
// ---------------------------------------------------------------------------

/**
 * The authenticated user record — the site's `userState` schema verbatim
 * (auth store: id, email, username, colors/effect/shadow, vip, vip_expires,
 * admin, moderator, ignored_users). All fields optional: the API is
 * unversioned and partial states have been observed.
 */
@Serializable
data class AuthUser(
    val id: Long = 0,
    val email: String? = null,
    val username: String? = null,
    @SerialName("username_color") val usernameColor: String? = null,
    @SerialName("username_effect") val usernameEffect: String? = null,
    @SerialName("username_shadow_color") val usernameShadowColor: String? = null,
    val vip: Boolean = false,
    @SerialName("vip_expires") val vipExpires: Long = 0,
    val admin: Boolean = false,
    val moderator: Boolean = false,
    /** User ids this account has blocked (chat ignore list). */
    @SerialName("ignored_users") val ignoredUsers: List<Long> = emptyList(),
)

/**
 * Login / OAuth-callback response. [session] is the bearer string for the
 * `Auth` header; [to] is an optional post-login redirect target (web-only —
 * the app ignores it).
 */
@Serializable
data class AuthResponse(
    val success: Boolean = false,
    val session: String? = null,
    val state: AuthUser? = null,
    val error: String? = null,
    val message: String? = null,
    val to: String? = null,
)

/** GET /api/auth/state — session validity probe. */
@Serializable
data class AuthStateResponse(
    val success: Boolean = false,
    val state: AuthUser? = null,
    val message: String? = null,
)

/** Generic {success, error, message} envelope (register/recover/verify/logout). */
@Serializable
data class AuthMessageResponse(
    val success: Boolean = false,
    val error: String? = null,
    val message: String? = null,
)

// ---------------------------------------------------------------------------
// Authenticated features
// ---------------------------------------------------------------------------

/**
 * GET /api/messages/{id} — a DM conversation with user [id]. The endpoint
 * answers "Authentication is required" without a session; the payload shape
 * is not observable without an account, so the models below are best-guess
 * and deliberately all-optional (tolerant parsing is the guard, per Phase 1).
 */
@Serializable
data class MessageThreadResponse(
    val success: Boolean = false,
    val data: DmThread? = null,
    val error: String? = null,
)

@Serializable
data class DmThread(
    val messages: List<DmMessage> = emptyList(),
)

@Serializable
data class DmMessage(
    val id: Long = 0,
    /** Sender user id; 0 → the local user when known from context. */
    val senderId: Long = 0,
    val username: String? = null,
    val text: String = "",
    /** Unix seconds. */
    val timestamp: Long = 0,
)

/** GET /api/user/blocks — the block list. */
@Serializable
data class BlocksResponse(
    val success: Boolean = false,
    val data: List<BlockedUser> = emptyList(),
    val error: String? = null,
)

@Serializable
data class BlockedUser(
    val id: Long = 0,
    val username: String? = null,
)

/** GET /api/user/vip — VIP status for the VIP settings screen. */
@Serializable
data class VipStatusResponse(
    val success: Boolean = false,
    val data: VipStatus? = null,
    val error: String? = null,
)

@Serializable
data class VipStatus(
    val active: Boolean = false,
    /** Unix seconds; 0 → unknown/not expiring. */
    @SerialName("expires_at") val expiresAt: Long = 0,
)

// ---------------------------------------------------------------------------
// OAuth
// ---------------------------------------------------------------------------

/**
 * The two OAuth providers the site offers (runtimeConfig: discordClientId /
 * twitchClientId). The callback is fixed site-wide:
 * `https://oauth.ppvservices.st/auth/callback` — the callback page POSTs
 * `{code, platform, redirect_uri}` to `POST /api/auth/callback`, which is
 * exactly what the app does when the Custom Tab lands back on it.
 */
enum class OAuthProvider(
    val id: String,
    val clientId: String,
    val authorizeUrl: String,
    val scope: String,
) {
    DISCORD(
        id = "discord",
        clientId = "1482767197116825671",
        authorizeUrl = "https://discord.com/oauth2/authorize",
        scope = "identify email",
    ),
    TWITCH(
        id = "twitch",
        clientId = "uvqlky91pmswvt33sipde8zhx3xifv",
        authorizeUrl = "https://id.twitch.tv/oauth2/authorize",
        scope = "user:read:email",
    ),
    ;

    /** The site-wide OAuth callback the providers redirect back to. */
    fun authorizeUrl(state: String, redirectUri: String = CALLBACK_URI): String =
        "$authorizeUrl?" +
            "client_id=${urlEncode(clientId)}" +
            "&redirect_uri=${urlEncode(redirectUri)}" +
            "&response_type=code" +
            "&scope=${urlEncode(scope)}" +
            "&state=${urlEncode(state)}"

    companion object {
        const val CALLBACK_URI = "https://oauth.ppvservices.st/auth/callback"

        /** Platform tag sent with the callback exchange (site uses its own). */
        const val PLATFORM = "android"

        internal fun urlEncode(value: String): String =
            java.net.URLEncoder.encode(value, "UTF-8").replace("+", "%20")
    }
}