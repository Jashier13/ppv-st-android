package st.ppvs.android.data.repo

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import st.ppvs.android.data.db.ChatMessageDao
import st.ppvs.android.data.db.ChatMessageEntity
import st.ppvs.android.domain.ChatBadge
import st.ppvs.android.domain.ChatMessage
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Room-backed per-stream chat history. The live socket (Phase 5, `ChatSocket`)
 * appends here and uses [lastUuid] for `reconnect={lastMessageUuid}` resume —
 * a reconnecting client only replays the messages it missed.
 */
@Singleton
class ChatRepository @Inject constructor(
    private val dao: ChatMessageDao,
) {

    fun history(streamId: Long): Flow<List<ChatMessageEntity>> = dao.observeStream(streamId)

    suspend fun append(messages: List<ChatMessageEntity>) {
        if (messages.isNotEmpty()) dao.insertAll(messages)
    }

    /** Last stored message uuid — feeds the WebSocket `reconnect` parameter. */
    suspend fun lastUuid(streamId: Long): String? = dao.lastMessage(streamId)?.uuid

    suspend fun clear(streamId: Long) = dao.clearStream(streamId)

    /** History as domain messages (renders colors/badges/flags/discord links). */
    fun domainHistory(streamId: Long): Flow<List<ChatMessage>> =
        history(streamId).map { rows -> rows.map { it.toDomain() } }
}

/** Persistence mapping — keeps `ChatMessageEntity` (storage) and `ChatMessage` (UI) in sync. */
fun ChatMessage.toEntity(streamId: Long) = ChatMessageEntity(
    uuid = uuid,
    streamId = streamId,
    username = username,
    color = color,
    effect = effect,
    shadowColor = shadowColor,
    text = text,
    timestamp = timestamp,
    badges = badges.takeIf { it.isNotEmpty() }?.joinToString(",") { it.name },
    country = country,
    discordUsername = discordUsername,
    discordId = discordId,
)

fun ChatMessageEntity.toDomain() = ChatMessage(
    uuid = uuid,
    username = username,
    text = text,
    color = color,
    effect = effect,
    shadowColor = shadowColor,
    badges = badges?.split(",")?.mapNotNull { name ->
        runCatching { ChatBadge.valueOf(name) }.getOrNull()
    }?.toSet().orEmpty(),
    country = country,
    discordUsername = discordUsername,
    discordId = discordId,
    timestamp = timestamp,
)