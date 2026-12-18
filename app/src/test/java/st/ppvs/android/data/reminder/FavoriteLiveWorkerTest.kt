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
 * Favorite-live worker: posts exactly one "is live" notification carrying
 * the stream name, and stays silent (successfully) on a missing stream id.
 */
@ExtendWith(RobolectricExtension::class)
@Config(sdk = [36], application = WorkManagerTestApp::class)
class FavoriteLiveWorkerTest {

    private fun postedNotifications(): List<Notification> {
        val manager = RuntimeEnvironment.getApplication()
            .getSystemService(NotificationManager::class.java)
        return shadowOf(manager).allNotifications
    }

    private fun worker(streamId: Long, name: String) =
        TestListenableWorkerBuilder<FavoriteLiveWorker>(
            RuntimeEnvironment.getApplication(),
        )
            .setInputData(
                workDataOf(
                    FavoriteLiveWorker.KEY_STREAM_ID to streamId,
                    FavoriteLiveWorker.KEY_STREAM_NAME to name,
                ),
            )
            .build()

    @Test
    fun `posts a live notification naming the stream`() = runBlocking {
        val result = worker(7L, "Grand Finals").doWork()

        assertEquals(ListenableWorker.Result.success(), result)
        val notifications = postedNotifications()
        assertEquals(1, notifications.size)
        val title = notifications[0].extras.getString(Notification.EXTRA_TITLE)
        assertTrue(title!!.contains("Grand Finals"), "title was: $title")
        assertTrue(title.contains("is live"), "title was: $title")
    }

    @Test
    fun `stays silent without a stream id`() = runBlocking {
        val result = worker(0L, "Grand Finals").doWork()

        assertEquals(ListenableWorker.Result.success(), result)
        assertTrue(postedNotifications().isEmpty())
    }
}