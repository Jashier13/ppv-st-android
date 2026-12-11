package st.ppvs.android.data.db

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [ScheduleCacheEntity::class, ChatMessageEntity::class],
    version = 2,
    exportSchema = false,
)
abstract class PpvsDatabase : RoomDatabase() {
    abstract fun scheduleCacheDao(): ScheduleCacheDao
    abstract fun chatMessageDao(): ChatMessageDao

    companion object {
        const val NAME = "ppvs.db"

        /** v1 → v2 (Phase 5): country flags + Discord-linked identities in chat. */
        val MIGRATION_1_2 = object : androidx.room.migration.Migration(1, 2) {
            override fun migrate(database: androidx.sqlite.db.SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE chat_messages ADD COLUMN country TEXT")
                database.execSQL("ALTER TABLE chat_messages ADD COLUMN discordUsername TEXT")
                database.execSQL("ALTER TABLE chat_messages ADD COLUMN discordId TEXT")
            }
        }
    }
}