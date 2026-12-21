package st.ppvs.android.ui.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import st.ppvs.android.data.auth.SessionStore
import st.ppvs.android.data.repo.ChatRepository
import st.ppvs.android.data.repo.EmotesRepository
import st.ppvs.android.data.repo.toEntity
import st.ppvs.android.data.ws.ChatSocket
import st.ppvs.android.domain.ChatConnectionState
import st.ppvs.android.domain.ChatEvent
import st.ppvs.android.domain.ChatMessage
import st.ppvs.android.domain.Poll
import javax.inject.Inject

/**
 * UDF state for the live chat panel (Phase 5). [joined] implements the
 * guest Enter-to-join gate: messages stream in regardless (chat works for
 * guests without login — the player is never gated on auth), but the input
 * only unlocks after the viewer explicitly joins.
 */
data class ChatUiState(
    val streamId: Long = 0,
    val messages: List<ChatMessage> = emptyList(),
    val connection: ChatConnectionState = ChatConnectionState.Idle,
    /** Latest viewer-count update from the socket; null → use stream detail viewers. */
    val liveViewers: Long? = null,
    val pinned: ChatMessage? = null,
    val poll: Poll? = null,
    val joined: Boolean = false,
    /** "This chat may contain foul language…" banner dismissal (per session). */
    val warningDismissed: Boolean = false,
    /** Option the local user voted for (prevents double votes while syncing). */
    val myVote: Long? = null,
    /** Set when a send could not be handed to an open socket; shown inline. */
    val sendError: String? = null,
) {
    val canSend: Boolean get() = joined && connection.isOpen
    val reconnecting: Boolean get() = connection is ChatConnectionState.Connecting && connection.attempt > 1
}

@HiltViewModel
class ChatViewModel @Inject constructor(
    private val chatSocket: ChatSocket,
    private val chatRepository: ChatRepository,
    private val emotesRepository: EmotesRepository,
    private val sessionStore: SessionStore,
) : ViewModel() {

    /** 7TV emote table (name → id) — fetched once, renders `:Name:` tokens. */
    val emotes: StateFlow<Map<String, String>> = emotesRepository.emotes

    init { viewModelScope.launch { emotesRepository.load() } }

    private val _uiState = MutableStateFlow(ChatUiState())
    val uiState: StateFlow<ChatUiState> = _uiState.asStateFlow()

    private var connection: st.ppvs.android.data.ws.ChatConnection? = null

    /**
     * Text of messages we have just sent locally, with their send time. The
     * site does not echo guest messages (E2ESmokeTest: the socket's SYSTEM
     * frame says "Please login to interact with other viewers"), so the sender's
     * own message is rendered optimistically; this registry lets [onEvent] drop
     * the server's echo of a logged-in send so it still renders exactly once.
     */
    private val pendingEcho = mutableListOf<Pair<String, Long>>()

    /** Bind the chat to [streamId]: loads Room history, connects the socket. */
    fun start(streamId: Long) {
        if (_uiState.value.streamId == streamId && connection != null) return
        connection?.disconnect()

        // Phase 7: a logged-in viewer has no guest join gate — the session
        // (sent to the socket as session_id) is the identity.
        val signedIn = sessionStore.currentSession() != null
        _uiState.value = ChatUiState(streamId = streamId, joined = signedIn)
        val connection = chatSocket.connect(
            streamId = streamId,
            lastUuidProvider = { chatRepository.lastUuid(streamId) },
            sessionIdProvider = sessionStore::currentSession,
        )
        this.connection = connection

        viewModelScope.launch {
            connection.state.collect { state -> _uiState.update { it.copy(connection = state) } }
        }
        viewModelScope.launch {
            connection.events.collect { event -> onEvent(streamId, event) }
        }
        viewModelScope.launch {
            chatRepository.domainHistory(streamId).collect { messages ->
                _uiState.update { it.copy(messages = messages) }
            }
        }
        viewModelScope.launch { connection.run() }
    }

    private fun onEvent(streamId: Long, event: ChatEvent) {
        viewModelScope.launch {
            when (event) {
                is ChatEvent.Message -> {
                    // Drop the server's echo of a message we just sent locally so
                    // it renders once (guests are never echoed; logged-in sends
                    // are). Match on text within a short window.
                    val now = System.currentTimeMillis()
                    val isEcho = pendingEcho.removeAll { (text, ts) ->
                        now - ts < ECHO_DEDUP_WINDOW_MS && text == event.message.text
                    }
                    if (!isEcho) {
                        // Persist first: Room is the render source (and lastUuid
                        // resume depends on it), so nothing observed is lost.
                        chatRepository.append(listOf(event.message.toEntity(streamId)))
                    }
                }

                is ChatEvent.ViewerCount ->
                    _uiState.update { it.copy(liveViewers = event.viewers) }

                is ChatEvent.Pinned -> _uiState.update { state ->
                    val pinned = event.message
                        ?: state.messages.firstOrNull { it.uuid == event.messageId }
                    state.copy(pinned = pinned)
                }

                is ChatEvent.PollUpdate ->
                    _uiState.update { it.copy(poll = event.poll, myVote = null) }

                is ChatEvent.VoteUpdate -> _uiState.update { state ->
                    val poll = state.poll?.takeIf { it.id == event.pollId } ?: return@update state
                    state.copy(
                        poll = poll.copy(
                            options = poll.options.map { option ->
                                option.copy(votes = event.optionVotes[option.id] ?: option.votes)
                            },
                        ),
                    )
                }
            }
        }
    }

    /** Guest Enter-to-join gate: unlocks the input. */
    fun join() = _uiState.update { it.copy(joined = true) }

    fun dismissWarning() = _uiState.update { it.copy(warningDismissed = true) }

    /**
     * `{"message":"<text>"}` — false when the socket is not open. On success the
     * message is also appended locally: the site does not echo guest messages,
     * so without this the sender's own message would vanish with no feedback.
     */
    fun send(text: String): Boolean {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return false
        val sent = connection?.send(trimmed) == true
        if (sent) {
            val now = System.currentTimeMillis()
            pendingEcho += trimmed to now
            val local = ChatMessage(
                uuid = "local-$now-${trimmed.hashCode()}",
                username = "You",
                text = trimmed,
                timestamp = now,
            )
            viewModelScope.launch {
                chatRepository.append(listOf(local.toEntity(_uiState.value.streamId)))
            }
            _uiState.update { it.copy(sendError = null) }
        } else {
            _uiState.update { it.copy(sendError = "Not connected — message not sent") }
        }
        return sent
    }

    fun dismissSendError() = _uiState.update { it.copy(sendError = null) }

    /** `{"vote":{"poll":id,"option":id}}` + optimistic local count. */
    fun vote(pollId: Long, optionId: Long): Boolean {
        if (_uiState.value.myVote != null) return false
        val sent = connection?.sendVote(pollId, optionId) == true
        _uiState.update { state ->
            val poll = state.poll?.takeIf { it.id == pollId } ?: return@update state
            state.copy(
                myVote = optionId,
                poll = poll.copy(
                    options = poll.options.map {
                        if (it.id == optionId) it.copy(votes = it.votes + 1) else it
                    },
                ),
            )
        }
        return sent
    }

    override fun onCleared() {
        connection?.disconnect()
        // No super.onCleared(): ViewModel.onCleared() is an empty no-op and
        // lint flags calling it (EmptySuperCall, QA-04).
    }

    companion object {
        /** A server message matching a local send within this window is its echo. */
        private const val ECHO_DEDUP_WINDOW_MS = 10_000L
    }
}