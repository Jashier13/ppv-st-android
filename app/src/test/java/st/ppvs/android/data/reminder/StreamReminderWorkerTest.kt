package st.ppvs.android.data.reminder

import android.app.Notification
import android.app.NotificationManager
import androidx.work.ListenableWorker
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.workDataOf
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.junit.jupiter.RobolectricExtension
import st.ppvs.android.adblock.WorkManagerTestApp

/**
 * Reminder worker: posts exactly one heads-up notification carrying the
 * stream name + local start time, and stays silent (successfully) when the
 * stream has already started by fire time.
 */
@ExtendWith(RobolectricExtension::class)
@Config(sdk = [36], application = WorkManagerTestApp::class)
class StreamReminderWorkerTest {

    private fun postedNotifications(): List<Notification> {
        val manager = RuntimeEnvironment.getApplication()
            .getSystemService(NotificationManager::class.java)
        return shadowOf(manager).allNotifications
    }

    private fun worker(startsAtSeconds: Long) = TestListenableWorkerBuilder<StreamReminderWorker>(
        RuntimeEnvironment.getApplication(),
    )
        .setInputData(
            workDataOf(
                StreamReminderWorker.KEY_STREAM_ID to 7L,
                StreamReminderWorker.KEY_STREAM_NAME to "Grand Finals",
                StreamReminderWorker.KEY_STARTS_AT to startsAtSeconds,
            ),
        )
        .build()

    @Test
    fun `posts a reminder notification for an upcoming stream`() = runBlocking {
        val startsAt = System.currentTimeMillis() / 1000 + 600
        val result = worker(startsAt).doWork()

        assertEquals(ListenableWorker.Result.success(), result)
        val notifications = postedNotifications()
        assertEquals(1, notifications.size)
        val text = notifications[0].extras.getString(Notification.EXTRA_TEXT)
        assertTrue(text!!.contains("Grand Finals"), "text was: $text")
        assertTrue(text.contains(" starts at "), "text was: $text")
    }

    @Test
    fun `stays silent when the stream already started`() = runBlocking {
        val startsAt = System.currentTimeMillis() / 1000 - 60
        val result = worker(startsAt).doWork()

        assertEquals(ListenableWorker.Result.success(), result)
        assertTrue(postedNotifications().isEmpty())
    }
}