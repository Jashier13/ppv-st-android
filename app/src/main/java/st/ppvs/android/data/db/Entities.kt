package st.ppvs.android.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Last good `/api/streams` payload — single row (id = 1).
 * Stored as the raw JSON response so parsing quirks can be re-applied on read
 * and the cache survives model changes.
 */
@Entity(tableName = "schedule_cache")
data class ScheduleCacheEntity(
    @PrimaryKey val id: Int = SINGLE_ROW,
    val payload: String,
    /** Unix millis when the payload was successfully fetched. */
    val fetchedAt: Long,
) {
    companion object {
        const val SINGLE_ROW = 1
    }
}

/**
 * Per-stream chat history. [uuid] is the server message id used for
 * `reconnect={lastMessageUuid}` resume in Phase 5.
 */
@Entity(
    tableName = "chat_messages",
    indices = [Index("streamId", "timestamp")],
)
data class ChatMessageEntity(
    @PrimaryKey val uuid: String,
    val streamId: Long,
    val username: String,
    val color: String? = null,
    val effect: String? = null,
    val shadowColor: String? = null,
    val text: String,
    /** Unix millis (client-side ordering). */
    val timestamp: Long,
    /** Comma-joined role badges: ADMIN, VIP, SYSTEM (ChatBadge names). */
    val badges: String? = null,
    /** ISO 3166-1 alpha-2 — rendered as a flag emoji (schema v2). */
    val country: String? = null,
    /** Discord-linked identity shown in chat (schema v2). */
    val discordUsername: String? = null,
    val discordId: String? = null,
)

/**
 * Followed ("favorite") stream. [name]/[poster]/[tag] are a snapshot taken
 * when the stream was favorited so the favorites list still renders offline
 * or after the stream drops off the schedule; [streamId] stays the join key
 * back into the live schedule.
 */
@Entity(tableName = "favorite_streams")
data class FavoriteStreamEntity(
    @PrimaryKey val streamId: Long,
    val name: String,
    val poster: String? = null,
    val tag: String? = null,
    /** Unix millis — favorites sort newest-first. */
    val addedAt: Long,
)

/**
 * "Recently watched" stream (schema v4). [name]/[poster]/[tag] are a
 * snapshot at watch time so the Home row renders offline or after the
 * stream drops off the schedule; [streamId] stays the join key back into
 * the live schedule (tapping a row opens that stream's player).
 */
@Entity(tableName = "watch_history")
data class WatchHistoryEntity(
    @PrimaryKey val streamId: Long,
    val name: String,
    val poster: String? = null,
    val tag: String? = null,
    /** Unix millis — history sorts newest-first. */
    val lastWatchedAt: Long,
)