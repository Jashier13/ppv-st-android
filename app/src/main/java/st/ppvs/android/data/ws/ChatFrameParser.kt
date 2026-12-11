package st.ppvs.android.data.ws

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import st.ppvs.android.domain.ChatBadge
import st.ppvs.android.domain.ChatEvent
import st.ppvs.android.domain.ChatMessage
import st.ppvs.android.domain.Poll
import st.ppvs.android.domain.PollOption
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Tolerant parser for chat WebSocket frames (`wss://ws.television.st/chat`).
 *
 * The payload shape was reconstructed from the web client (ppv-st-research.md
 * §5.5): a `type` discriminator plus `message` / viewer-count / pinned / poll
 * traffic. The API is unversioned and field names drift, so every field is
 * read through alias lists and unknown frames are ignored — a parse failure
 * must never kill the chat connection.
 */
@Singleton
class ChatFrameParser @Inject constructor(
    private val json: Json,
) {

    /** Parse one raw frame; returns 0..n events (never throws). */
    fun parse(text: String): List<ChatEvent> {
        val root = runCatching {
            val element = json.parseToJsonElement(text)
            // Some chat backends batch events: {"events":[...]} or a top-level array.
            when {
                element is JsonArray -> element
                element is JsonObject && element["events"] is JsonArray ->
                    (element["events"] as JsonArray)
                else -> listOf(element)
            }
        }.getOrNull() ?: return emptyList()

        return root.mapNotNull { frame -> frame as? JsonObject }.mapNotNull { parseObject(it) }
    }

    private fun parseObject(frame: JsonObject): ChatEvent? {
        val type = stringFrom(listOf(frame), "type", "event", "kind")
            ?.lowercase()
            ?.replace('.', '_')
        // Chat frames may nest the payload one level down.
        val data = frame.firstObject("data", "payload")

        return when (type) {
            "message", "chat", "chat_message", "new_message" -> {
                val body = data?.let { messageOrNull(it) } ?: messageOrNull(frame)
                body?.let(ChatEvent::Message)
            }

            "viewers", "viewer_count", "viewers_update", "count", "viewersupdate" ->
                longFrom(listOf(data, frame), "viewers", "viewer_count", "count", "viewers_total")
                    ?.let(ChatEvent::ViewerCount)

            "pinned", "pinned_message", "pin" -> {
                val id = stringFrom(listOf(data, frame), "message_id", "messageId", "uuid", "id")
                val inline = firstObjectSafe(listOf(data, frame), "message", "chat")
                    ?.let { messageOrNull(it) }
                ChatEvent.Pinned(id, inline)
            }

            "poll", "poll_update", "new_poll", "pollupdate" -> {
                // Payload may sit at top level, under `data`, or under `poll`.
                val source = data ?: frame.firstObject("poll") ?: frame
                parsePoll(source)?.let(ChatEvent::PollUpdate)
            }

            "vote", "vote_update", "votes", "voteupdate" -> {
                val source = data ?: frame.firstObject("vote") ?: frame
                val pollId = longFrom(listOf(source), "poll", "poll_id", "pollId", "id")
                val votes = parseVoteCounts(source)
                if (pollId != null && votes.isNotEmpty()) ChatEvent.VoteUpdate(pollId, votes) else null
            }

            // Welcome/badges/system frames are decorative (a System welcome
            // message is observed on the site) — parsed, not rendered.
            else -> null
        }
    }

    // -- message -------------------------------------------------------------

    /** Null when the object carries no message body (caller drops it). */
    private fun messageOrNull(obj: JsonObject): ChatMessage? {
        val now = System.currentTimeMillis()
        val uuid = stringFrom(listOf(obj), "uuid", "message_id", "messageId", "id")
            ?: "tmp-$now-${obj.hashCode()}"
        val text = stringFrom(listOf(obj), "message", "text", "content", "body")
        val username = stringFrom(listOf(obj), "username", "user", "name")
        if (text.isNullOrBlank() && username == null) return null
        return ChatMessage(
            uuid = uuid,
            username = username.orEmpty(),
            text = text.orEmpty(),
            color = stringFrom(listOf(obj), "username_color", "color"),
            effect = stringFrom(listOf(obj), "username_effect", "effect"),
            shadowColor = stringFrom(listOf(obj), "username_shadow_color", "shadow_color", "shadowColor"),
            badges = parseBadges(obj),
            country = stringFrom(listOf(obj), "country", "country_code", "countryCode", "flag")
                ?.takeIf { it.length == 2 },
            discordUsername = stringFrom(listOf(obj), "discord_username", "discordUsername"),
            discordId = stringFrom(listOf(obj), "discord_id", "discordId"),
            timestamp = now,
        )
    }

    private fun parseBadges(obj: JsonObject): Set<ChatBadge> {
        val fromFlags = buildSet {
            if (obj.boolFrom("is_admin", "isAdmin", "admin")) add(ChatBadge.ADMIN)
            if (obj.boolFrom("is_vip", "isVip", "vip")) add(ChatBadge.VIP)
        }
        val raw = obj["badges"] ?: obj["roles"] ?: obj["role"]
        val names = when (raw) {
            is JsonArray -> raw.mapNotNull { it as? JsonPrimitive }
            is JsonPrimitive -> listOf(raw)
            else -> emptyList()
        }
        return fromFlags + names.mapNotNull { primitive ->
            when (primitive.contentOrNull?.lowercase()) {
                "admin", "administrator", "owner" -> ChatBadge.ADMIN
                "vip", "moderator", "mod" -> ChatBadge.VIP
                "system", "bot" -> ChatBadge.SYSTEM
                else -> null
            }
        }
    }

    // -- poll ----------------------------------------------------------------

    private fun parsePoll(obj: JsonObject): Poll? {
        val id = longFrom(listOf(obj), "id", "poll", "poll_id") ?: return null
        val question = stringFrom(listOf(obj), "question", "text", "title", "name")
        return Poll(
            id = id,
            question = question,
            options = parseOptions(obj["options"] ?: obj["choices"]),
        )
    }

    private fun parseOptions(element: JsonElement?): List<PollOption> = when (element) {
        is JsonArray -> element.mapIndexedNotNull { index, item ->
            when (item) {
                is JsonObject -> PollOption(
                    id = longFrom(listOf(item), "id", "option", "option_id") ?: index.toLong(),
                    label = stringFrom(listOf(item), "label", "text", "title", "name").orEmpty(),
                    votes = longFrom(listOf(item), "votes", "count", "total") ?: 0,
                )
                is JsonPrimitive -> PollOption(id = index.toLong(), label = item.contentOrNull.orEmpty())
                else -> null
            }
        }
        is JsonObject -> element.entries.mapIndexed { index, (key, value) ->
            val votes = (value as? JsonObject)?.let { longFrom(listOf(it), "votes", "count") } ?: 0
            PollOption(id = key.toLongOrNull() ?: index.toLong(), label = key, votes = votes)
        }
        else -> emptyList()
    }

    /** Authoritative vote counts: `{"votes": {optionId: n}}` or one option+count. */
    private fun parseVoteCounts(obj: JsonObject): Map<Long, Long> {
        val votes = obj["votes"] ?: obj["counts"]
        if (votes is JsonObject) {
            return votes.entries.mapNotNull { (key, value) ->
                val count = (value as? JsonPrimitive)?.contentOrNull?.toLongOrNull() ?: return@mapNotNull null
                val optionId = key.toLongOrNull()
                    ?: longFrom(listOf(obj), "option", "option_id", "id")
                optionId?.let { it to count }
            }.toMap()
        }
        val optionId = longFrom(listOf(obj), "option", "option_id", "id")
        val count = longFrom(listOf(obj), "votes", "count", "total")
        return if (optionId != null && count != null) mapOf(optionId to count) else emptyMap()
    }

    // -- tolerant field accessors ----------------------------------------------

    private fun stringFrom(sources: List<JsonObject?>, vararg keys: String): String? {
        for (source in sources) {
            if (source == null) continue
            for (key in keys) {
                val value = source[key]
                if (value is JsonPrimitive && value !is JsonArray) {
                    value.contentOrNull?.takeIf { it.isNotBlank() && it != "null" }?.let { return it }
                }
            }
        }
        return null
    }

    private fun longFrom(sources: List<JsonObject?>, vararg keys: String): Long? {
        for (source in sources) {
            if (source == null) continue
            for (key in keys) {
                val value = source[key]
                if (value is JsonPrimitive) {
                    value.contentOrNull?.trim()?.toLongOrNull()?.let { return it }
                }
            }
        }
        return null
    }

    private fun JsonObject.firstObject(vararg keys: String): JsonObject? =
        keys.firstNotNullOfOrNull { this[it] as? JsonObject }

    private fun firstObjectSafe(sources: List<JsonObject?>, vararg keys: String): JsonObject? =
        sources.firstNotNullOfOrNull { it?.firstObject(*keys) }

    private fun JsonObject.boolFrom(vararg keys: String): Boolean = keys.any {
        (this[it] as? JsonPrimitive)?.let { p -> p.content == "true" || p.content == "1" } == true
    }
}