package st.ppvs.android.data.db

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [ScheduleCacheEntity::class, ChatMessageEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class PpvsDatabase : RoomDatabase() {
    abstract fun scheduleCacheDao(): ScheduleCacheDao
    abstract fun chatMessageDao(): ChatMessageDao

    companion object {
        const val NAME = "ppvs.db"
    }
}