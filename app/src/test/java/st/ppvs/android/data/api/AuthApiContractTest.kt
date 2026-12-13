package st.ppvs.android.data.api

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import retrofit2.Retrofit
import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import st.ppvs.android.domain.OAuthProvider
import java.util.concurrent.TimeUnit

/**
 * Phase-7 auth contract tests (MockWebServer3). The wire facts under test are
 * the ones verified live against api.ppv.st on 2026-12-12 and in the site's
 * JS bundle: form-urlencoded bodies with the site's exact field names, the
 * `{success, session, state}` login envelope, and the OAuth callback exchange.
 */
class AuthApiContractTest {

    private lateinit var server: MockWebServer
    private lateinit var api: AuthApi

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    @BeforeEach
    fun setUp() {
        server = MockWebServer()
        server.start()
        val retrofit = Retrofit.Builder()
            .baseUrl(server.url("/"))
            .client(OkHttpClient.Builder().callTimeout(10, TimeUnit.SECONDS).build())
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
        api = retrofit.create(AuthApi::class.java)
    }

    @AfterEach
    fun tearDown() {
        server.close()
    }

    // -- POST /api/auth/login --------------------------------------------------

    @Test
    fun `login posts form-encoded login+password and parses session+state`() = runTest {
        server.enqueue(
            MockResponse.Builder().body(
                """{"success":true,"session":"sess-abc","state":{
                    "id":42,"email":"u@example.com","username":"tester",
                    "username_color":"#ff0000","vip":true,"vip_expires":1900000000,
                    "admin":false,"moderator":false,"ignored_users":[7,8]}}""",
            ).build(),
        )
        val response = api.login("tester", "hunter2hunter2")

        val request = server.takeRequest(5, TimeUnit.SECONDS)!!
        assertEquals("POST", request.method)
        assertEquals("/api/auth/login", request.url.encodedPath)
        assertTrue(
            request.headers["Content-Type"].orEmpty()
                .startsWith("application/x-www-form-urlencoded"),
        )
        val body = request.body?.utf8().orEmpty()
        assertTrue(body.contains("login=tester"), body)
        assertTrue(body.contains("password=hunter2hunter2"), body)

        assertTrue(response.success)
        assertEquals("sess-abc", response.session)
        val user = response.state!!
        assertEquals(42L, user.id)
        assertEquals("tester", user.username)
        assertEquals("#ff0000", user.usernameColor)
        assertTrue(user.vip)
        assertEquals(1900000000L, user.vipExpires)
        assertEquals(listOf(7L, 8L), user.ignoredUsers)
    }

    @Test
    fun `login failure surfaces the server error`() = runTest {
        server.enqueue(
            MockResponse.Builder()
                .body("""{"success":false,"error":"Invalid credentials"}""")
                .build(),
        )
        val response = api.login("x", "y")
        assertFalse(response.success)
        assertEquals("Invalid credentials", response.error)
        assertNull(response.session)
    }

    // -- POST /api/auth/register ----------------------------------------------

    @Test
    fun `register posts the site's field names incl turnstile token`() = runTest {
        server.enqueue(
            MockResponse.Builder().body("""{"success":true,"message":"Check your email"}""").build(),
        )
        val response = api.register("tester", "u@example.com", "pw1", "pw2", "ts-token")

        val body = server.takeRequest(5, TimeUnit.SECONDS)!!.body?.utf8().orEmpty()
        assertTrue(body.contains("username=tester"), body)
        assertTrue(body.contains("email=u%40example.com"), body)
        assertTrue(body.contains("password_1=pw1"), body)
        assertTrue(body.contains("password_2=pw2"), body)
        assertTrue(body.contains("token=ts-token"), body)
        assertTrue(response.success)
        assertEquals("Check your email", response.message)
    }

    // -- POST /api/auth/callback (OAuth) ----------------------------------------

    @Test
    fun `oauth callback posts code+platform+redirect_uri`() = runTest {
        server.enqueue(
            MockResponse.Builder()
                .body("""{"success":true,"session":"oauth-sess","state":{"id":9,"username":"oauthy"}}""")
                .build(),
        )
        val response = api.oauthCallback(
            "code-123",
            OAuthProvider.PLATFORM,
            OAuthProvider.CALLBACK_URI,
        )

        val request = server.takeRequest(5, TimeUnit.SECONDS)!!
        assertEquals("/api/auth/callback", request.url.encodedPath)
        val body = request.body?.utf8().orEmpty()
        assertTrue(body.contains("code=code-123"), body)
        assertTrue(body.contains("platform=android"), body)
        assertTrue(
            body.contains("redirect_uri=https%3A%2F%2Foauth.ppvservices.st%2Fauth%2Fcallback"),
            body,
        )
        assertTrue(response.success)
        assertEquals("oauth-sess", response.session)
        assertEquals("oauthy", response.state?.username)
    }

    // -- GET /api/auth/state -----------------------------------------------------

    @Test
    fun `state probe parses both the valid and the logged-out shapes`() = runTest {
        server.enqueue(
            MockResponse.Builder()
                .body("""{"success":true,"state":{"id":1,"username":"ok"}}""")
                .build(),
        )
        server.enqueue(
            MockResponse.Builder()
                .body(
                    """{"success":false,"message":"You have been logged out. Please login again.","state":{}}""",
                )
                .build(),
        )

        val ok = api.state()
        assertTrue(ok.success)
        assertEquals("ok", ok.state?.username)

        val loggedOut = api.state()
        assertFalse(loggedOut.success)
        assertEquals("You have been logged out. Please login again.", loggedOut.message)
    }

    // -- authenticated features ----------------------------------------------------

    @Test
    fun `blocks + messages + vip parse tolerantly`() = runTest {
        server.enqueue(
            MockResponse.Builder()
                .body("""{"success":true,"data":[{"id":5,"username":"blocker"}]}""")
                .build(),
        )
        server.enqueue(
            MockResponse.Builder()
                .body(
                    """{"success":true,"data":{"messages":[
                        {"id":1,"senderId":5,"username":"blocker","text":"hi","timestamp":1700000000}]}}""",
                )
                .build(),
        )
        server.enqueue(
            MockResponse.Builder()
                .body("""{"success":true,"data":{"active":true,"expires_at":1900000000}}""")
                .build(),
        )

        val blocks = api.blocks()
        assertEquals(listOf(5L), blocks.data.map { it.id })
        assertEquals("blocker", blocks.data[0].username)

        val thread = api.messages(5)
        assertEquals("hi", thread.data?.messages?.single()?.text)

        val vip = api.vip()
        assertTrue(vip.data!!.active)
        assertEquals(1900000000L, vip.data!!.expiresAt)
    }

    @Test
    fun `unauthenticated probes surface the server's auth error`() = runTest {
        server.enqueue(
            MockResponse.Builder()
                .body("""{"success":false,"error":"Authentication is required to access this endpoint."}""")
                .build(),
        )
        val blocks = api.blocks()
        assertFalse(blocks.success)
        assertTrue(blocks.error.orEmpty().contains("Authentication is required"))
    }
}