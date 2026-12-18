package st.ppvs.android.data.reminder

import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequest
import androidx.work.WorkManager
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import st.ppvs.android.data.repo.FavoritesRepository
import st.ppvs.android.data.repo.Schedule
import st.ppvs.android.data.repo.SettingsRepository
import st.ppvs.android.data.repo.StreamsRepository
import st.ppvs.android.domain.Stream
import st.ppvs.android.domain.StreamCategory

/**
 * Reminder reconciliation: unique-work enqueue with the right delay,
 * cancellation of dropped streams, the disabled-settings path and the
 * cache-based re-arm. WorkManager is mocked statically; the persisted id
 * set behaves like DataStore (writes feed the flow).
 */
class StreamReminderSchedulerTest {

    private val settings = mockk<SettingsRepository>()
    private val streamsRepository = mockk<StreamsRepository>()
    private val favoritesRepository = mockk<FavoritesRepository>()
    private val workManager = mockk<WorkManager>(relaxed = true)

    private val remindersPref = MutableStateFlow(true)
    private val scheduledIds = MutableStateFlow<Set<Long>>(emptySet())
    private val favoriteLivePref = MutableStateFlow(true)
    private val favoriteIds = MutableStateFlow<Set<Long>>(emptySet())
    private val notifiedIds = MutableStateFlow<Set<Long>>(emptySet())

    @BeforeEach
    fun setUp() {
        // WorkManager.getInstance is a @JvmStatic companion function: the
        // static bridge delegates to the Companion, so mock the Companion
        // (mockkStatic on the class does not intercept the bridge).
        mockkObject(WorkManager.Companion)
        every { WorkManager.getInstance(any()) } returns workManager
        every { settings.streamRemindersEnabled } returns remindersPref
        every { settings.scheduledReminderIds } returns scheduledIds
        coEvery { settings.setScheduledReminderIds(any()) } coAnswers {
            scheduledIds.value = firstArg()
        }
        every { settings.favoriteLiveNotificationsEnabled } returns favoriteLivePref
        every { settings.favoriteLiveNotifiedIds } returns notifiedIds
        coEvery { settings.setFavoriteLiveNotifiedIds(any()) } coAnswers {
            notifiedIds.value = firstArg()
        }
        every { favoritesRepository.observeIds() } returns favoriteIds
    }

    @AfterEach
    fun tearDown() {
        unmockkObject(WorkManager.Companion)
    }

    private fun scheduler() =
        StreamReminderScheduler(mockk(), settings, streamsRepository, favoritesRepository)

    private fun schedule(startsAtSeconds: Long, vararg ids: Long): Schedule = Schedule(
        categories = listOf(
            StreamCategory(
                category = "Cat",
                id = 1,
                streams = ids.map { Stream(id = it, name = "Stream $it", startsAt = startsAtSeconds) },
            ),
        ),
        fetchedAt = System.currentTimeMillis(),
        fromCache = false,
    )

    @Test
    fun `sync enqueues one unique work per upcoming stream with the lead delay`() = runTest {
        val now = System.currentTimeMillis()
        val startsAt = (now + 60 * 60 * 1000L) / 1000 // starts in 1h → fires in 45 min
        val requests = mutableListOf<OneTimeWorkRequest>()

        scheduler().sync(schedule(startsAt, 10L, 11L))

        verify(exactly = 2) {
            workManager.enqueueUniqueWork(any(), ExistingWorkPolicy.REPLACE, capture(requests))
        }
        // WorkSpec.initialDelay is stored in milliseconds.
        requests.forEach { request ->
            val delay = request.workSpec.initialDelay
            assertTrue(delay in 44 * 60 * 1000L..46 * 60 * 1000L, "delay was $delay ms")
        }
        assertEquals(setOf(10L, 11L), scheduledIds.value)
        verify(exactly = 0) { workManager.cancelUniqueWork(any()) }
    }

    @Test
    fun `sync cancels reminders of streams that dropped off the schedule`() = runTest {
        scheduledIds.value = setOf(10L, 11L)
        val startsAt = (System.currentTimeMillis() + 60 * 60 * 1000L) / 1000

        scheduler().sync(schedule(startsAt, 10L))

        verify(exactly = 1) { workManager.cancelUniqueWork("stream-reminder-11") }
        verify(exactly = 1) {
            workManager.enqueueUniqueWork(eq("stream-reminder-10"), any(), any<OneTimeWorkRequest>())
        }
        assertEquals(setOf(10L), scheduledIds.value)
    }

    @Test
    fun `disabled reminders cancel everything and skip enqueue`() = runTest {
        remindersPref.value = false
        scheduledIds.value = setOf(10L)

        scheduler().sync(schedule(System.currentTimeMillis() / 1000 + 3600, 10L))

        verify(exactly = 1) { workManager.cancelUniqueWork("stream-reminder-10") }
        verify(exactly = 0) { workManager.enqueueUniqueWork(any(), any(), any<OneTimeWorkRequest>()) }
        assertTrue(scheduledIds.value.isEmpty())
    }

    @Test
    fun `resyncFromCache re-arms from the cached schedule`() = runTest {
        val startsAt = (System.currentTimeMillis() + 60 * 60 * 1000L) / 1000
        coEvery { streamsRepository.cachedOnce() } returns schedule(startsAt, 42L)

        scheduler().resyncFromCache()

        verify(exactly = 1) {
            workManager.enqueueUniqueWork(
                eq("stream-reminder-42"),
                eq(ExistingWorkPolicy.REPLACE),
                any<OneTimeWorkRequest>(),
            )
        }
        assertEquals(setOf(42L), scheduledIds.value)
    }

    @Test
    fun `resyncFromCache without cache or while disabled is a no-op`() = runTest {
        coEvery { streamsRepository.cachedOnce() } returns null
        scheduler().resyncFromCache()
        verify(exactly = 0) { workManager.enqueueUniqueWork(any(), any(), any<OneTimeWorkRequest>()) }

        remindersPref.value = false
        coEvery { streamsRepository.cachedOnce() } returns
            schedule(System.currentTimeMillis() / 1000 + 3600, 7L)
        scheduler().resyncFromCache()
        verify(exactly = 0) { workManager.enqueueUniqueWork(any(), any(), any<OneTimeWorkRequest>()) }
    }

    // -- Favorite live notifications -----------------------------------------

    private fun liveSchedule(vararg ids: Long): Schedule = Schedule(
        categories = listOf(
            StreamCategory(
                category = "Cat",
                id = 1,
                streams = ids.map {
                    Stream(id = it, name = "Stream $it", alwaysLive = true)
                },
            ),
        ),
        fetchedAt = System.currentTimeMillis(),
        fromCache = false,
    )

    @Test
    fun `sync enqueues a live favorite once per episode`() = runTest {
        favoriteIds.value = setOf(10L)

        scheduler().sync(liveSchedule(10L))

        verify(exactly = 1) {
            workManager.enqueueUniqueWork(
                eq("favorite-live-10"),
                eq(ExistingWorkPolicy.KEEP),
                any<OneTimeWorkRequest>(),
            )
        }
        assertEquals(setOf(10L), notifiedIds.value)

        // Same episode, another sync: no double notification.
        scheduler().sync(liveSchedule(10L))
        verify(exactly = 1) {
            workManager.enqueueUniqueWork(eq("favorite-live-10"), any(), any<OneTimeWorkRequest>())
        }
    }

    @Test
    fun `sync cancels and forgets a favorite that went offline`() = runTest {
        notifiedIds.value = setOf(10L)

        // Stream 10 no longer live (absent from the live schedule).
        scheduler().sync(liveSchedule())

        verify(exactly = 1) { workManager.cancelUniqueWork("favorite-live-10") }
        assertTrue(notifiedIds.value.isEmpty())
    }

    @Test
    fun `disabled favorite-live notifications cancel pending work`() = runTest {
        favoriteLivePref.value = false
        notifiedIds.value = setOf(10L)

        scheduler().sync(liveSchedule(10L))

        verify(exactly = 1) { workManager.cancelUniqueWork("favorite-live-10") }
        verify(exactly = 0) { workManager.enqueueUniqueWork(any(), any(), any<OneTimeWorkRequest>()) }
        assertTrue(notifiedIds.value.isEmpty())
    }
}