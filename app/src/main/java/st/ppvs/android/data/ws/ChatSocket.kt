package st.ppvs.android.data.ws

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import st.ppvs.android.domain.ChatConnectionState
import st.ppvs.android.domain.ChatEvent
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton
import kotlin.coroutines.resume

/**
 * Entry point for chat connections. One [ChatConnection] per open stream —
 * created by the chat ViewModel, run on its scope, disconnected on dispose.
 *
 * Uses the *plain* OkHttp client on purpose: the domain-failover interceptor
 * retargets hosts for the REST API, while the chat host (`ws.television.st`)
 * is fixed and must not be rewritten.
 */
@Singleton
class ChatSocket @Inject constructor(
    @Named("plain") private val client: OkHttpClient,
    private val json: Json,
) {
    /** [lastUuidProvider] feeds the `reconnect={lastMessageUuid}` resume param;
     * it is re-read on every (re)connect so replayed history is never re-fetched
     * from scratch. [sessionIdProvider] feeds the Phase-7 chat identity: the
     * site sends `{"session_id":<session>}` right after connecting (verified
     * in its JS bundle), which is what makes chat messages carry the
     * account's username/colors instead of a guest identity. */
    fun connect(
        streamId: Long,
        lastUuidProvider: suspend () -> String?,
        sessionIdProvider: () -> String? = { null },
    ): ChatConnection =
        ChatConnection(
            json = json,
            frameParser = ChatFrameParser(json),
            streamId = streamId,
            lastUuidProvider = lastUuidProvider,
            sessionIdProvider = sessionIdProvider,
            openSocket = { request, listener -> client.newWebSocket(request, listener) },
        )
}

/** How the previous socket generation ended — decides whether to reconnect. */
internal enum class CloseOutcome { NORMAL, ABRUPT }

/**
 * Chat WebSocket connection with reconnect state machine:
 *
 * ```
 * Idle → Connecting(1) → Open(1) ──abrupt close──▶ (backoff) → Connecting(2) → …
 *                 └──user disconnect / normal close(1000)──▶ Closed (terminal)
 * ```
 *
 * Reconnects retry `channel={streamId}` plus `reconnect={lastMessageUuid}`
 * (from [lastUuidProvider]) so the server replays messages missed during the
 * disconnect. Backoff is exponential, capped at [MAX_BACKOFF_MS], and retried
 * indefinitely while the connection object is running (the ViewModel scope
 * bounds it to the player screen).
 *
 * Not thread-safe by construction except [send]/[sendVote]/[disconnect],
 * which may be called from the UI thread; [run] belongs to a single coroutine.
 */
class ChatConnection internal constructor(
    private val json: Json,
    private val frameParser: ChatFrameParser,
    private val streamId: Long,
    private val lastUuidProvider: suspend () -> String?,
    private val sessionIdProvider: () -> String? = { null },
    private val openSocket: (Request, WebSocketListener) -> WebSocket,
    private val backoffBaseMs: Long = 1_000,
) {

    private val _state = MutableStateFlow<ChatConnectionState>(ChatConnectionState.Idle)
    val state: StateFlow<ChatConnectionState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<ChatEvent>(extraBufferCapacity = EVENT_BUFFER)
    /** Parsed inbound events. Delivered on the collector's context. */
    val events: SharedFlow<ChatEvent> = _events.asSharedFlow()

    @Volatile
    private var socket: WebSocket? = null

    @Volatile
    private var closedByUser = false

    /** True between onOpen and the close callback — gates outbound sends. */
    @Volatile
    private var open = false

    /**
     * Run the connection loop until normal close, user disconnect, or scope
     * cancellation. Terminal: call once, from the owning coroutine scope.
     */
    suspend fun run() {
        var attempt = 0
        var reason: String? = null
        while (!closedByUser) {
            attempt++
            _state.value = ChatConnectionState.Connecting(attempt)
            val outcome = runCatching { awaitGeneration() }
                .getOrDefault(CloseOutcome.ABRUPT)
            if (closedByUser) break
            if (outcome == CloseOutcome.NORMAL) {
                reason = "server closed the connection"
                break
            }
            reason = "connection lost (attempt $attempt)"
            delay(backoffMs(attempt, backoffBaseMs))
        }
        open = false
        _state.value = ChatConnectionState.Closed(reason)
    }

    private suspend fun awaitGeneration(): CloseOutcome {
        val request = buildUrl()
        return suspendCancellableCoroutine<CloseOutcome> { cont ->
        val done = AtomicBoolean(false)
        val listener = object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: okhttp3.Response) {
                socket = webSocket
                open = true
                // Phase 7 chat identity: announce the session the same way the
                // site's client does. Re-sent on every generation so a reconnect
                // after login (or logout) re-identifies correctly.
                sessionIdProvider()?.let { session ->
                    val payload = buildJsonObject { put("session_id", session) }
                    webSocket.send(payload.toString())
                }
                _state.value = ChatConnectionState.Open(currentAttempt())
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                frameParser.parse(text).forEach { event -> _events.tryEmit(event) }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: okhttp3.Response?) {
                finish(CloseOutcome.ABRUPT)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                finish(if (code == NORMAL_CLOSE_CODE) CloseOutcome.NORMAL else CloseOutcome.ABRUPT)
            }

            private fun finish(outcome: CloseOutcome) {
                open = false
                socket = null
                if (done.compareAndSet(false, true) && cont.isActive) {
                    cont.resume(outcome)
                }
            }
        }
        openSocket(request, listener)
        cont.invokeOnCancellation {
            open = false
            socket?.cancel()
        }
        }
    }

    private fun currentAttempt(): Int =
        (_state.value as? ChatConnectionState.Connecting)?.attempt ?: 1

    private suspend fun buildUrl(): Request {
        val builder = okhttp3.HttpUrl.Builder()
            // HttpUrl only models http/https; okhttp rewrites the wss:// prefix
            // back to https when the request string is parsed (see below).
            .scheme("https")
            .host(CHAT_HOST)
            .addPathSegments("chat")
            .addQueryParameter("channel", streamId.toString())
        // Resume param is read fresh per generation: replays only the gap.
        runCatching { lastUuidProvider() }.getOrNull()?.let { builder.addQueryParameter("reconnect", it) }
        val url = builder.build()
        // Request.Builder.url(String) maps "wss:" → "https:" internally — the
        // supported way to express a WebSocket URL (HttpUrl.Builder itself
        // rejects the wss scheme with IllegalArgumentException).
        return Request.Builder().url("wss://" + url.toString().removePrefix("https://")).build()
    }

    // -- outbound ---------------------------------------------------------------

    /** `{"message":"<text>"}` — false when not connected. */
    fun send(text: String): Boolean {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || !open) return false
        val payload = buildJsonObject { put("message", trimmed) }
        return socket?.send(payload.toString()) ?: false
    }

    /** `{"vote":{"poll":id,"option":id}}` — false when not connected. */
    fun sendVote(pollId: Long, optionId: Long): Boolean {
        if (!open) return false
        val payload = buildJsonObject {
            putJsonObject("vote") {
                put("poll", pollId)
                put("option", optionId)
            }
        }
        return socket?.send(payload.toString()) ?: false
    }

    /** Leave the stream: close the socket and end [run] with [ChatConnectionState.Closed]. */
    fun disconnect() {
        closedByUser = true
        open = false
        socket?.close(NORMAL_CLOSE_CODE, null)
        socket?.cancel()
    }

    companion object {
        const val CHAT_HOST = "ws.television.st"
        const val NORMAL_CLOSE_CODE = 1000
        const val MAX_BACKOFF_MS = 30_000L
        private const val EVENT_BUFFER = 256

        /** 1s, 2s, 4s, 8s, 16s, 30s (capped), … */
        internal fun backoffMs(attempt: Int, baseMs: Long = 1_000): Long =
            (baseMs shl (attempt - 1).coerceIn(0, 30)).coerceAtMost(MAX_BACKOFF_MS)
    }
}