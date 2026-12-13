package st.ppvs.android.data.api

import retrofit2.http.DELETE
import retrofit2.http.Field
import retrofit2.http.FormUrlEncoded
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path
import st.ppvs.android.domain.AuthMessageResponse
import st.ppvs.android.domain.AuthResponse
import st.ppvs.android.domain.AuthStateResponse
import st.ppvs.android.domain.BlocksResponse
import st.ppvs.android.domain.MessageThreadResponse
import st.ppvs.android.domain.VipStatusResponse

/**
 * Auth + authenticated-feature endpoints (Phase 7).
 *
 * Contract verified live against api.ppv.st on 2026-12-12 and against the
 * site's JS bundle:
 *  - every write is `application/x-www-form-urlencoded` (the site's API
 *    helper posts URLSearchParams; JSON bodies fail with "Missing parameters"),
 *  - the session string travels in the `Auth` request header (added by
 *    [st.ppvs.android.data.auth.AuthInterceptor]),
 *  - login/register/recover/verify/callback field names are the site's own:
 *    `login`+`password`, `username`+`email`+`password_1`+`password_2`+`token`
 *    (Turnstile), `email`+`token`, `code`+`password`, `code`,
 *    `code`+`platform`+`redirect_uri`.
 *
 * Paths go through the same domain-failover interceptor as the rest of the
 * API; form bodies are replayable, so retries stay safe.
 */
interface AuthApi {

    /** `POST /api/auth/login` — `login` accepts username *or* email. */
    @FormUrlEncoded
    @POST("api/auth/login")
    suspend fun login(
        @Field("login") login: String,
        @Field("password") password: String,
    ): AuthResponse

    /** `POST /api/auth/register` — `token` is the Turnstile token. */
    @FormUrlEncoded
    @POST("api/auth/register")
    suspend fun register(
        @Field("username") username: String,
        @Field("email") email: String,
        @Field("password_1") password1: String,
        @Field("password_2") password2: String,
        @Field("token") turnstileToken: String,
    ): AuthMessageResponse

    /** `POST /api/auth/recover` — emails a reset link carrying `?code=`. */
    @FormUrlEncoded
    @POST("api/auth/recover")
    suspend fun recover(
        @Field("email") email: String,
        @Field("token") turnstileToken: String,
    ): AuthMessageResponse

    /** `PATCH /api/auth/recover` — completes the reset with the emailed code. */
    @FormUrlEncoded
    @PATCH("api/auth/recover")
    suspend fun recoverReset(
        @Field("code") code: String,
        @Field("password") password: String,
    ): AuthMessageResponse

    /** `POST /api/auth/verify` — sends the verification email. */
    @FormUrlEncoded
    @POST("api/auth/verify")
    suspend fun verifyEmail(
        @Field("email") email: String,
        @Field("token") turnstileToken: String,
    ): AuthMessageResponse

    /** `PATCH /api/auth/verify` — confirms the emailed code. */
    @FormUrlEncoded
    @PATCH("api/auth/verify")
    suspend fun verifyCode(@Field("code") code: String): AuthMessageResponse

    /** `GET /api/auth/state` — session probe; also refreshes the user state. */
    @GET("api/auth/state")
    suspend fun state(): AuthStateResponse

    /** `GET /api/auth/logout` — server-side session invalidation. */
    @GET("api/auth/logout")
    suspend fun logout(): AuthMessageResponse

    /**
     * `POST /api/auth/callback` — exchanges an OAuth code. The site's
     * `/auth/callback` page posts exactly this; [platform] is "android" for
     * the app and [redirectUri] the site-wide callback URI.
     */
    @FormUrlEncoded
    @POST("api/auth/callback")
    suspend fun oauthCallback(
        @Field("code") code: String,
        @Field("platform") platform: String,
        @Field("redirect_uri") redirectUri: String,
    ): AuthResponse

    // -- authenticated features ---------------------------------------------

    /** `GET /api/messages/{id}` — DM conversation with user [id]. */
    @GET("api/messages/{id}")
    suspend fun messages(@Path("id") userId: Long): MessageThreadResponse

    /** `GET /api/user/blocks` — block list. */
    @GET("api/user/blocks")
    suspend fun blocks(): BlocksResponse

    /**
     * `DELETE /api/user/blocks/{id}` — unblock. The site's block page
     * (`/user/blocks/{id}`) is the reference; the exact verb is a
     * best-guess until an authenticated probe confirms it.
     */
    @DELETE("api/user/blocks/{id}")
    suspend fun unblock(@Path("id") userId: Long): AuthMessageResponse

    /** `GET /api/user/vip` — VIP status. */
    @GET("api/user/vip")
    suspend fun vip(): VipStatusResponse
}