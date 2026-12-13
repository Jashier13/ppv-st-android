package st.ppvs.android.data.ws

import app.cash.turbine.test
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import st.ppvs.android.domain.ChatConnectionState
import st.ppvs.android.domain.ChatEvent
import java.io.IOException

/**
 * Phase 5: chat socket state machine + reconnect logic (task-list Turbine item).
 *
 * The [ChatConnection.openSocket] seam swaps in a [FakeWebSocket] so tests
 * drive connect/open/message/close/fail deterministically under virtual time.
 * The connection loop runs on an [UnconfinedTestDispatcher]: every listener
 * callback resumes it eagerly, so state transitions happen exactly when the
 * test triggers them — no sleeps, no polling.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ChatConnectionTest {

    // -- harness -----------------------------------------------------------------

    private class Harness(
        lastUuid: () -> String? = { null },
        sessionId: () -> String? = { null },
    ) {
        val requests = mutableListOf<Request>()
        val sockets = mutableListOf<FakeWebSocket>()
        var uuidReads = 0

        val connection = ChatConnection(
            json = Json { ignoreUnknownKeys = true },
            frameParser = ChatFrameParser(Json { ignoreUnknownKeys = true }),
            streamId = 42,
            lastUuidProvider = { uuidReads++; lastUuid() },
            sessionIdProvider = sessionId,
            openSocket = { request, listener ->
                FakeWebSocket().also { ws ->
                    ws.listener = listener
                    requests += request
                    sockets += ws
                }
            },
            // Tiny backoff so reconnect generations turn over in virtual time.
            backoffBaseMs = 10,
        )
    }

    private fun TestScope.eagerRun(h: Harness) =
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { h.connection.run() }

    // -- happy path ---------------------------------------------------------------

    @Test
    fun `connect opens, parses messages, and ends on normal close`() = runTest {
        val h = Harness()
        val events = mutableListOf<ChatEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            h.connection.events.collect { events += it }
        }

        h.connection.state.test {
            assertEquals(ChatConnectionState.Idle, awaitItem())
            eagerRun(h)
            assertEquals(ChatConnectionState.Connecting(1), awaitItem())
            h.sockets.single().open()
            assertEquals(ChatConnectionState.Open(1), awaitItem())

            h.sockets[0].message("""{"type":"message","uuid":"m1","username":"bob","message":"hi"}""")
            h.sockets[0].message("not json at all")
            h.sockets[0].message("""{"type":"viewers","viewers":1234}""")
            runCurrent()
            assertEquals(2, events.size, "malformed frames drop without killing the stream")
            val message = events[0] as ChatEvent.Message
            assertEquals("m1", message.message.uuid)
            assertEquals("bob", message.message.username)
            assertEquals("hi", message.message.text)
            assertEquals(ChatEvent.ViewerCount(1234), events[1])

            h.sockets[0].closeNormal()
            val closed = awaitItem() as ChatConnectionState.Closed
            assertFalse(closed.isOpen)
            assertEquals("server closed the connection", closed.reason)
        }

        runCurrent()
        assertEquals(1, h.sockets.size, "normal close is terminal — no reconnect")
    }

    // -- reconnect ----------------------------------------------------------------

    @Test
    fun `abrupt close reconnects with channel and the freshest reconnect uuid`() = runTest {
        var uuid: String? = null
        val h = Harness(lastUuid = { uuid })

        h.connection.state.test {
            assertEquals(ChatConnectionState.Idle, awaitItem())
            val run = eagerRun(h)
            assertEquals(ChatConnectionState.Connecting(1), awaitItem())
            h.sockets[0].open()
            assertEquals(ChatConnectionState.Open(1), awaitItem())

            // A message lands; the repo would store it and feed the resume param.
            uuid = "msg-42"
            h.sockets[0].fail()

            // The backoff delay is fast-forwarded by the test scheduler while
            // awaitItem suspends; generation 2 dials in with the resume param.
            assertEquals(ChatConnectionState.Connecting(2), awaitItem())
            // okhttp models WebSocket URLs as https HttpUrls (wss prefix is
            // rewritten at request-parse time; TLS comes from the scheme).
            assertEquals("https", h.requests[1].url.scheme)
            assertEquals(ChatConnection.CHAT_HOST, h.requests[1].url.host)
            assertEquals("42", h.requests[1].url.queryParameter("channel"))
            assertNull(h.requests[0].url.queryParameter("reconnect"))
            assertEquals("msg-42", h.requests[1].url.queryParameter("reconnect"))
            assertTrue(h.uuidReads >= 2, "resume param re-read per generation")

            h.sockets[1].open()
            assertEquals(ChatConnectionState.Open(2), awaitItem())

            h.connection.disconnect()
            assertTrue(awaitItem() is ChatConnectionState.Closed)
            assertTrue(run.isCompleted)
        }
        assertEquals(2, h.sockets.size)
    }

    @Test
    fun `first connection carries channel but no reconnect param when no history`() = runTest {
        val h = Harness(lastUuid = { null })
        eagerRun(h)

        assertEquals(1, h.sockets.size)
        val url = h.requests.single().url
        assertEquals("https", url.scheme, "okhttp normalizes wss:// to https (WebSocket upgrade is implicit)")
        assertEquals(ChatConnection.CHAT_HOST, url.host)
        assertEquals("/chat", url.encodedPath)
        assertEquals("42", url.queryParameter("channel"))
        assertNull(url.queryParameter("reconnect"))
    }

    // -- user disconnect ------------------------------------------------------------

    @Test
    fun `user disconnect closes the socket and terminates the loop`() = runTest {
        val h = Harness()

        h.connection.state.test {
            assertEquals(ChatConnectionState.Idle, awaitItem())
            val run = eagerRun(h)
            assertEquals(ChatConnectionState.Connecting(1), awaitItem())
            h.sockets[0].open()
            assertEquals(ChatConnectionState.Open(1), awaitItem())

            h.connection.disconnect()
            assertTrue(awaitItem() is ChatConnectionState.Closed)
            assertEquals(1000, h.sockets[0].closedCode, "user leave closes with 1000")
            assertTrue(run.isCompleted)
        }

        runCurrent()
        assertEquals(1, h.sockets.size, "no reconnect after user disconnect")
        assertFalse(h.connection.send("late"), "sends are gated off after disconnect")
    }

    // -- Phase 7 chat identity ----------------------------------------------------

    @Test
    fun `session is announced as session_id right after open`() = runTest {
        val h = Harness(sessionId = { "sess-9" })
        eagerRun(h)

        assertFalse(h.sockets[0].sent.contains("""{"session_id":"sess-9"}"""),
            "no identity before the socket opens")
        h.sockets[0].open()
        assertEquals(listOf("""{"session_id":"sess-9"}"""), h.sockets[0].sent)
    }

    @Test
    fun `guest connections announce nothing`() = runTest {
        val h = Harness() // no session
        eagerRun(h)
        h.sockets[0].open()
        assertTrue(h.sockets[0].sent.isEmpty())
    }

    // -- outbound ------------------------------------------------------------------

    @Test
    fun `send and sendVote are gated on open and emit the wire payloads`() = runTest {
        val h = Harness()
        eagerRun(h)

        assertFalse(h.connection.send("hi"), "send before open fails")
        assertFalse(h.connection.sendVote(1, 2), "vote before open fails")

        h.sockets[0].open()
        assertFalse(h.connection.send("   "), "blank messages are dropped")
        assertTrue(h.connection.send("  hello  "))
        assertTrue(h.connection.sendVote(7, 3))
        assertEquals(
            listOf("""{"message":"hello"}""", """{"vote":{"poll":7,"option":3}}"""),
            h.sockets[0].sent,
        )
    }

    // -- backoff policy ---------------------------------------------------------------

    @Test
    fun `backoff grows exponentially and caps at 30s`() {
        assertEquals(1_000, ChatConnection.backoffMs(1))
        assertEquals(2_000, ChatConnection.backoffMs(2))
        assertEquals(4_000, ChatConnection.backoffMs(3))
        assertEquals(16_000, ChatConnection.backoffMs(5))
        assertEquals(30_000, ChatConnection.backoffMs(6))
        assertEquals(30_000, ChatConnection.backoffMs(99))
        assertEquals(1_000, ChatConnection.backoffMs(-3), "degenerate attempts clamp to base")
    }
}

/** Test double: records outbound sends, fires listener callbacks on demand. */
private class FakeWebSocket : WebSocket {
    var listener: WebSocketListener? = null
    val sent = mutableListOf<String>()
    var closedCode: Int? = null
    private val request = Request.Builder().url("wss://ws.test/chat").build()

    override fun request(): Request = request
    override fun queueSize(): Long = 0
    override fun send(text: String): Boolean {
        sent += text
        return true
    }

    override fun send(bytes: ByteString): Boolean = true

    override fun close(code: Int, reason: String?): Boolean {
        closedCode = code
        listener?.onClosed(this, code, reason.orEmpty())
        return true
    }

    override fun cancel() {
        listener?.onFailure(this, IOException("canceled"), null)
    }

    fun open() {
        listener?.onOpen(
            this,
            Response.Builder()
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .code(101)
                .message("Switching Protocols")
                .build(),
        )
    }

    fun message(text: String) = listener?.onMessage(this, text)

    fun fail() = listener?.onFailure(this, IOException("boom"), null)

    fun closeNormal() = close(1000, null)
}