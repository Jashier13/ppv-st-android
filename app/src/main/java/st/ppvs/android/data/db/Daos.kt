package st.ppvs.android.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ScheduleCacheDao {

    @Query("SELECT * FROM schedule_cache WHERE id = :id")
    fun observe(id: Int = ScheduleCacheEntity.SINGLE_ROW): Flow<ScheduleCacheEntity?>

    @Query("SELECT * FROM schedule_cache WHERE id = :id")
    suspend fun get(id: Int = ScheduleCacheEntity.SINGLE_ROW): ScheduleCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ScheduleCacheEntity)

    @Query("DELETE FROM schedule_cache")
    suspend fun clear()
}

@Dao
interface ChatMessageDao {

    @Query("SELECT * FROM chat_messages WHERE streamId = :streamId ORDER BY timestamp ASC")
    fun observeStream(streamId: Long): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_messages WHERE streamId = :streamId ORDER BY timestamp DESC LIMIT 1")
    suspend fun lastMessage(streamId: Long): ChatMessageEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(messages: List<ChatMessageEntity>)

    @Query("DELETE FROM chat_messages WHERE streamId = :streamId")
    suspend fun clearStream(streamId: Long)
}

@Dao
interface FavoriteStreamDao {

    @Query("SELECT * FROM favorite_streams ORDER BY addedAt DESC")
    fun observeAll(): Flow<List<FavoriteStreamEntity>>

    @Query("SELECT streamId FROM favorite_streams")
    fun observeIds(): Flow<List<Long>>

    @Query("SELECT EXISTS(SELECT 1 FROM favorite_streams WHERE streamId = :streamId)")
    suspend fun exists(streamId: Long): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: FavoriteStreamEntity)

    @Query("DELETE FROM favorite_streams WHERE streamId = :streamId")
    suspend fun delete(streamId: Long)
}