package st.ppvs.android.data.reminder

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import st.ppvs.android.data.repo.FavoritesRepository
import st.ppvs.android.data.repo.Schedule
import st.ppvs.android.data.repo.SettingsRepository
import st.ppvs.android.data.repo.StreamsRepository
import st.ppvs.android.domain.FavoriteLivePlanner
import st.ppvs.android.domain.StreamReminderPlanner
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Keeps the set of pending stream-start reminders in sync with the schedule.
 *
 * Called from [st.ppvs.android.ui.streams.StreamsViewModel] on every cached
 * load and successful refresh: [sync] enqueues one unique one-time
 * [StreamReminderWorker] per upcoming scheduled stream (fire time =
 * `starts_at - LEAD_MILLIS`), cancels the work of streams that dropped off
 * the schedule, and persists the scheduled id set in DataStore so
 * [cancelAll] (settings toggle off) can clean up precisely — a blanket
 * `cancelAllWork()` would also kill the ad-filter engine's periodic work.
 *
 * Re-enqueue uses [ExistingWorkPolicy.REPLACE], so a moved `starts_at`
 * simply re-arms the same unique work; the diff only cancels removals.
 *
 * Also reconciles "followed stream is live now" notifications
 * ([FavoriteLiveWorker]): every sync diffs the live favorites against the
 * persisted notified-id set — newly live favorites enqueue an immediate
 * one-shot, favorites that went offline have their work cancelled and are
 * forgotten (so the next live episode re-arms). Gated by its own settings
 * toggle, independent of [streamRemindersEnabled].
 */
@Singleton
class StreamReminderScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settingsRepository: SettingsRepository,
    private val streamsRepository: StreamsRepository,
    private val favoritesRepository: FavoritesRepository,
) {

    /** Reconciles pending reminders against [schedule] (null = nothing cached yet). */
    suspend fun sync(schedule: Schedule?) {
        if (!settingsRepository.streamRemindersEnabled.first()) {
            cancelAll()
            return
        }
        val now = System.currentTimeMillis()
        val planned = StreamReminderPlanner.plan(
            categories = schedule?.categories.orEmpty(),
            nowMillis = now,
            leadMillis = LEAD_MILLIS,
        )
        val workManager = WorkManager.getInstance(context)
        planned.forEach { reminder ->
            val request = OneTimeWorkRequestBuilder<StreamReminderWorker>()
                .setInputData(
                    androidx.work.workDataOf(
                        StreamReminderWorker.KEY_STREAM_ID to reminder.streamId,
                        StreamReminderWorker.KEY_STREAM_NAME to reminder.name,
                        StreamReminderWorker.KEY_STARTS_AT to reminder.startsAt,
                    ),
                )
                .setInitialDelay(reminder.fireAtMillis - now, TimeUnit.MILLISECONDS)
                .build()
            workManager.enqueueUniqueWork(
                uniqueName(reminder.streamId),
                ExistingWorkPolicy.REPLACE,
                request,
            )
        }
        val plannedIds = planned.map { it.streamId }.toSet()
        val previous = settingsRepository.scheduledReminderIds.first()
        (previous - plannedIds).forEach { id ->
            workManager.cancelUniqueWork(uniqueName(id))
        }
        settingsRepository.setScheduledReminderIds(plannedIds)
        syncFavoriteLives(schedule)
    }

    /**
     * Reconciles "favorite is live now" one-shots against [schedule].
     * Newly live favorites (not in the notified set) enqueue immediately;
     * favorites that dropped out of the live set are cancelled and forgotten.
     * The notified set is persisted at enqueue time, so repeated syncs while
     * a stream stays live never double-notify.
     */
    private suspend fun syncFavoriteLives(schedule: Schedule?) {
        val workManager = WorkManager.getInstance(context)
        if (!settingsRepository.favoriteLiveNotificationsEnabled.first()) {
            cancelFavoriteLives()
            return
        }
        val favoriteIds = favoritesRepository.observeIds().first()
        val live = FavoriteLivePlanner.plan(
            favoriteIds = favoriteIds,
            categories = schedule?.categories.orEmpty(),
            nowMillis = System.currentTimeMillis(),
        )
        val liveIds = live.map { it.streamId }.toSet()
        val previous = settingsRepository.favoriteLiveNotifiedIds.first()
        (liveIds - previous).forEach { id ->
            val stream = live.first { it.streamId == id }
            val request = OneTimeWorkRequestBuilder<FavoriteLiveWorker>()
                .setInputData(
                    androidx.work.workDataOf(
                        FavoriteLiveWorker.KEY_STREAM_ID to id,
                        FavoriteLiveWorker.KEY_STREAM_NAME to stream.name,
                    ),
                )
                .build()
            // KEEP: the notified set is persisted below, so a repeat sync of
            // the same episode never re-enqueues; a pending work is never lost.
            workManager.enqueueUniqueWork(
                FavoriteLiveWorker.uniqueName(id),
                ExistingWorkPolicy.KEEP,
                request,
            )
        }
        (previous - liveIds).forEach { id ->
            workManager.cancelUniqueWork(FavoriteLiveWorker.uniqueName(id))
        }
        settingsRepository.setFavoriteLiveNotifiedIds(liveIds)
    }

    /** Cancels every pending favorite-live work and forgets the notified set. */
    suspend fun cancelFavoriteLives() {
        val workManager = WorkManager.getInstance(context)
        settingsRepository.favoriteLiveNotifiedIds.first().forEach { id ->
            workManager.cancelUniqueWork(FavoriteLiveWorker.uniqueName(id))
        }
        settingsRepository.setFavoriteLiveNotifiedIds(emptySet())
    }

    /** Cancels every recorded reminder (settings toggle off) and clears the record. */
    suspend fun cancelAll() {
        val workManager = WorkManager.getInstance(context)
        settingsRepository.scheduledReminderIds.first().forEach { id ->
            workManager.cancelUniqueWork(uniqueName(id))
        }
        settingsRepository.setScheduledReminderIds(emptySet())
    }

    /**
     * Re-arms reminders from the cached schedule — used when the settings
     * toggle flips back on (no network fetch needed; the cache is current
     * enough for fire-time planning).
     */
    suspend fun resyncFromCache() {
        if (!settingsRepository.streamRemindersEnabled.first()) return
        sync(streamsRepository.cachedOnce())
    }

    companion object {
        /** Notify 15 minutes before the scheduled start. */
        const val LEAD_MILLIS = 15 * 60 * 1000L

        fun uniqueName(streamId: Long) = "stream-reminder-$streamId"

        fun favoriteUniqueName(streamId: Long) = FavoriteLiveWorker.uniqueName(streamId)
    }
}