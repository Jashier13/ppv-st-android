package st.ppvs.android.data.reminder

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import st.ppvs.android.MainActivity
import st.ppvs.android.R

/**
 * Fires the "followed stream is live now" notification (enqueued by
 * [StreamReminderScheduler.syncFavoriteLives] when a favorite appears live
 * on a schedule load; see [st.ppvs.android.domain.FavoriteLivePlanner]).
 *
 * Same shape as [StreamReminderWorker]: plain [CoroutineWorker], everything
 * it needs travels in the work input, tap opens [MainActivity] with
 * [MainActivity.EXTRA_STREAM_ID] → [st.ppvs.android.ui.navigation.PendingStreamNavigation].
 * Separate channel so live notifications can be tuned/turned off
 * independently of start reminders.
 */
class FavoriteLiveWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val streamId = inputData.getLong(KEY_STREAM_ID, 0L)
        if (streamId <= 0L) return Result.success()
        val name = inputData.getString(KEY_STREAM_NAME).orEmpty()
        postNotification(streamId, name.ifBlank { "Stream" })
        return Result.success()
    }

    private fun postNotification(streamId: Long, name: String) {
        val manager = applicationContext.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                applicationContext.getString(R.string.favorite_live_channel_name),
                NotificationManager.IMPORTANCE_HIGH,
            ),
        )
        val intent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_STREAM_ID, streamId)
        }
        val contentIntent = PendingIntent.getActivity(
            applicationContext,
            streamId.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_reminder)
            .setContentTitle("$name is live")
            .setContentText("A stream you follow started airing.")
            .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
            .setAutoCancel(true)
            .setContentIntent(contentIntent)
            .build()
        manager.notify(streamId.toInt(), notification)
    }

    companion object {
        const val KEY_STREAM_ID = "stream_id"
        const val KEY_STREAM_NAME = "stream_name"
        const val CHANNEL_ID = "ppvs_favorite_live"

        /** Unique-work name; mirrors [StreamReminderScheduler.favoriteUniqueName]. */
        fun uniqueName(streamId: Long) = "favorite-live-$streamId"
    }
}