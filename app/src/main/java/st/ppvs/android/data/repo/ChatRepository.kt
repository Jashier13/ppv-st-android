package st.ppvs.android.data.repo

import kotlinx.coroutines.flow.Flow
import st.ppvs.android.data.db.ChatMessageDao
import st.ppvs.android.data.db.ChatMessageEntity
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Room-backed per-stream chat history. The live socket (Phase 5) appends here
 * and uses [lastUuid] for `reconnect={lastMessageUuid}` resume.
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
}