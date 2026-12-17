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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Fires one stream-start reminder notification (scheduled by
 * [StreamReminderScheduler] ~15 min before `starts_at`).
 *
 * Plain [CoroutineWorker] on purpose: everything it needs travels in the
 * work input (stream id/name/start time), so no DI factory is required.
 * Tapping the notification opens [MainActivity] with [MainActivity.EXTRA_STREAM_ID],
 * which the nav host turns into a player navigation.
 */
class StreamReminderWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val streamId = inputData.getLong(KEY_STREAM_ID, 0L)
        val name = inputData.getString(KEY_STREAM_NAME).orEmpty()
        val startsAt = inputData.getLong(KEY_STARTS_AT, 0L)
        // The schedule may have moved since this work was queued: skip
        // (successfully) when the stream has already started.
        if (startsAt > 0 && startsAt * 1000L <= System.currentTimeMillis()) {
            return Result.success()
        }
        postNotification(streamId, name.ifBlank { "Stream" }, startsAt)
        return Result.success()
    }

    private fun postNotification(streamId: Long, name: String, startsAt: Long) {
        val manager = applicationContext.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                applicationContext.getString(R.string.reminder_channel_name),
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
        val startText = if (startsAt > 0) {
            // Built per call: caching Locale.getDefault() in a companion val
            // is the ConstantLocale trap (the default locale can change at
            // runtime — lint QA-04).
            " starts at " + SimpleDateFormat("HH:mm", Locale.getDefault())
                .format(Date(startsAt * 1000L))
        } else {
            " is starting soon"
        }
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_reminder)
            .setContentTitle("Starting soon")
            .setContentText("$name$startText")
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(contentIntent)
            .build()
        manager.notify(streamId.toInt(), notification)
    }

    companion object {
        const val KEY_STREAM_ID = "stream_id"
        const val KEY_STREAM_NAME = "stream_name"
        const val KEY_STARTS_AT = "starts_at"
        const val CHANNEL_ID = "ppvs_stream_reminders"
    }
}