package st.ppvs.android.di

import android.content.Context
import androidx.room.Room
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import st.ppvs.android.data.db.ChatMessageDao
import st.ppvs.android.data.db.FavoriteStreamDao
import st.ppvs.android.data.db.PpvsDatabase
import st.ppvs.android.data.db.ScheduleCacheDao
import st.ppvs.android.data.db.WatchHistoryDao
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): PpvsDatabase =
        Room.databaseBuilder(context, PpvsDatabase::class.java, PpvsDatabase.NAME)
            .addMigrations(
                PpvsDatabase.MIGRATION_1_2,
                PpvsDatabase.MIGRATION_2_3,
                PpvsDatabase.MIGRATION_3_4,
            )
            .build()

    @Provides
    fun provideScheduleCacheDao(db: PpvsDatabase): ScheduleCacheDao = db.scheduleCacheDao()

    @Provides
    fun provideChatMessageDao(db: PpvsDatabase): ChatMessageDao = db.chatMessageDao()

    @Provides
    fun provideFavoriteStreamDao(db: PpvsDatabase): FavoriteStreamDao = db.favoriteStreamDao()

    @Provides
    fun provideWatchHistoryDao(db: PpvsDatabase): WatchHistoryDao = db.watchHistoryDao()
}