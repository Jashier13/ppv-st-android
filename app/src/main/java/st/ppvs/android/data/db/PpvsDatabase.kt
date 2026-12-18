package st.ppvs.android.data.db

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        ScheduleCacheEntity::class,
        ChatMessageEntity::class,
        FavoriteStreamEntity::class,
        WatchHistoryEntity::class,
    ],
    version = 4,
    exportSchema = false,
)
abstract class PpvsDatabase : RoomDatabase() {
    abstract fun scheduleCacheDao(): ScheduleCacheDao
    abstract fun chatMessageDao(): ChatMessageDao
    abstract fun favoriteStreamDao(): FavoriteStreamDao
    abstract fun watchHistoryDao(): WatchHistoryDao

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

        /** v2 → v3: followed ("favorite") streams. */
        val MIGRATION_2_3 = object : androidx.room.migration.Migration(2, 3) {
            override fun migrate(database: androidx.sqlite.db.SupportSQLiteDatabase) {
                database.execSQL(
                    "CREATE TABLE IF NOT EXISTS `favorite_streams` " +
                        "(`streamId` INTEGER NOT NULL PRIMARY KEY, " +
                        "`name` TEXT NOT NULL, " +
                        "`poster` TEXT, " +
                        "`tag` TEXT, " +
                        "`addedAt` INTEGER NOT NULL)",
                )
            }
        }

        /** v3 → v4: "recently watched" history (Home continue-watching row). */
        val MIGRATION_3_4 = object : androidx.room.migration.Migration(3, 4) {
            override fun migrate(database: androidx.sqlite.db.SupportSQLiteDatabase) {
                database.execSQL(
                    "CREATE TABLE IF NOT EXISTS `watch_history` " +
                        "(`streamId` INTEGER NOT NULL PRIMARY KEY, " +
                        "`name` TEXT NOT NULL, " +
                        "`poster` TEXT, " +
                        "`tag` TEXT, " +
                        "`lastWatchedAt` INTEGER NOT NULL)",
                )
            }
        }
    }
}