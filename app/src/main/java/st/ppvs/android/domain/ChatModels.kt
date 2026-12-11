package st.ppvs.android.domain

/**
 * Live-chat domain models (Phase 5).
 *
 * Wire protocol (ppv-st-research.md §5.5):
 * `wss://ws.television.st/chat?channel={streamId}[&reconnect={lastMessageUuid}]`
 * — outbound `{"message":"<text>"}` and `{"vote":{"poll":id,"option":id}}`.
 * The API is unversioned and the chat payload shape was only observed through
 * the web client, so frames are parsed tolerantly in `data/ws/ChatFrameParser`
 * and everything here is schema-agnostic.
 */

/** Role badges observed in chat (Admin/VIP) plus the System welcome message. */
enum class ChatBadge { ADMIN, VIP, SYSTEM }

/**
 * One chat message. [effect]/[shadowColor] are free-form strings from the
 * server (`username_effect`, `username_shadow_color`); the UI maps the ones
 * it knows and renders unknown values plainly. [country] is an ISO 3166-1
 * alpha-2 code rendered as a flag emoji. Discord-linked identities carry
 * [discordUsername]/[discordId] alongside the chat identity.
 */
data class ChatMessage(
    val uuid: String,
    val username: String,
    val text: String,
    val color: String? = null,
    val effect: String? = null,
    val shadowColor: String? = null,
    val badges: Set<ChatBadge> = emptySet(),
    val country: String? = null,
    val discordUsername: String? = null,
    val discordId: String? = null,
    /** Client arrival time (unix millis) — used for ordering local history. */
    val timestamp: Long = 0,
)

data class PollOption(
    val id: Long,
    val label: String,
    val votes: Long = 0,
)

data class Poll(
    val id: Long,
    val question: String? = null,
    val options: List<PollOption> = emptyList(),
    /** Unix millis; null = no known end. */
    val endsAt: Long? = null,
)

/** Parsed inbound chat frame. Unknown frame types are dropped by the parser. */
sealed interface ChatEvent {
    data class Message(val message: ChatMessage) : ChatEvent
    data class ViewerCount(val viewers: Long) : ChatEvent
    /** [messageId] references an existing message; [message] carries the body
     * when the server sends the pinned message inline. Null/null clears. */
    data class Pinned(val messageId: String?, val message: ChatMessage?) : ChatEvent
    data class PollUpdate(val poll: Poll) : ChatEvent
    /** Authoritative per-option vote counts for an in-flight poll. */
    data class VoteUpdate(val pollId: Long, val optionVotes: Map<Long, Long>) : ChatEvent
}

/**
 * Chat socket state machine. `Connecting(attempt >= 2)` means a reconnect is
 * in progress (the UI shows "Reconnecting…"); [Closed] is terminal — either
 * the server closed normally or the user left the stream.
 */
sealed interface ChatConnectionState {
    data object Idle : ChatConnectionState
    data class Connecting(val attempt: Int) : ChatConnectionState
    data class Open(val attempt: Int) : ChatConnectionState
    data class Closed(val reason: String?) : ChatConnectionState

    val isOpen: Boolean get() = this is Open
}