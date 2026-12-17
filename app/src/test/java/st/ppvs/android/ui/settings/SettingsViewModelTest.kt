package st.ppvs.android.ui.settings

import app.cash.turbine.test
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import st.ppvs.android.adblock.AdFilterEngine
import st.ppvs.android.data.reminder.StreamReminderScheduler
import st.ppvs.android.data.repo.Schedule
import st.ppvs.android.data.repo.SettingsRepository
import st.ppvs.android.data.repo.StreamsRepository
import st.ppvs.android.data.repo.ThemeMode

/**
 * Settings VM (Phase 4): the ad-block toggle persists AND applies to the
 * engine immediately; "report an ad" forwards the trimmed rule.
 */
class SettingsViewModelTest {

    private val repository = mockk<SettingsRepository>(relaxed = true)
    private val adFilter = mockk<AdFilterEngine>(relaxed = true)
    private val streamsRepository = mockk<StreamsRepository>()
    private val reminderScheduler = mockk<StreamReminderScheduler>(relaxed = true)
    private val adBlockPref = MutableStateFlow(true)
    private val analyticsPref = MutableStateFlow(true)
    private val remindersPref = MutableStateFlow(true)

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        every { repository.adBlockEnabled } returns adBlockPref
        every { repository.themeMode } returns MutableStateFlow(ThemeMode.DARK)
        every { repository.analyticsEnabled } returns analyticsPref
        every { repository.streamRemindersEnabled } returns remindersPref
        // Persisted writes feed the preference flow, like DataStore does.
        coEvery { repository.setAdBlockEnabled(any()) } coAnswers {
            adBlockPref.value = firstArg()
        }
        coEvery { repository.setAnalyticsEnabled(any()) } coAnswers {
            analyticsPref.value = firstArg()
        }
        coEvery { repository.setStreamRemindersEnabled(any()) } coAnswers {
            remindersPref.value = firstArg()
        }
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private val authRepository = mockk<st.ppvs.android.data.repo.AuthRepository>(relaxed = true)

    private fun viewModel() =
        SettingsViewModel(repository, adFilter, streamsRepository, authRepository, reminderScheduler)

    @Test
    fun `ad-block toggle persists and applies to the engine`() = runTest {
        val vm = viewModel()
        vm.adBlockEnabled.test {
            assertEquals(true, awaitItem()) // default on
            vm.setAdBlockEnabled(false)
            assertEquals(false, awaitItem())
        }
        coVerify(exactly = 1) { repository.setAdBlockEnabled(false) }
        verify(exactly = 1) { adFilter.setEnabled(false) }
    }

    @Test
    fun `report an ad forwards the trimmed rule`() {
        viewModel().reportAd("  ||ads.example^\$third-party  ")
        verify(exactly = 1) { adFilter.reportAd("||ads.example^\$third-party") }
    }

    @Test
    fun `blank report is ignored`() {
        viewModel().reportAd("   ")
        verify(exactly = 0) { adFilter.reportAd(any()) }
    }

    @Test
    fun `analytics toggle persists`() = runTest {
        val vm = viewModel()
        vm.analyticsEnabled.test {
            assertEquals(true, awaitItem()) // default on
            vm.setAnalyticsEnabled(false)
            assertEquals(false, awaitItem())
        }
        coVerify(exactly = 1) { repository.setAnalyticsEnabled(false) }
    }

    @Test
    fun `stream reminders toggle persists and cancels or re-arms the scheduler`() = runTest {
        val vm = viewModel()
        vm.streamRemindersEnabled.test {
            assertEquals(true, awaitItem()) // default on
            vm.setStreamRemindersEnabled(false)
            assertEquals(false, awaitItem())
            vm.setStreamRemindersEnabled(true)
            assertEquals(true, awaitItem())
        }
        coVerify(exactly = 1) { repository.setStreamRemindersEnabled(false) }
        coVerify(exactly = 1) { reminderScheduler.cancelAll() }
        coVerify(exactly = 1) { reminderScheduler.resyncFromCache() }
    }

    @Test
    fun `iptv export renders the cached schedule`() = runTest {
        val schedule = Schedule(
            categories = listOf(
                st.ppvs.android.domain.StreamCategory(
                    category = "Football",
                    id = 1,
                    streams = listOf(
                        st.ppvs.android.domain.Stream(
                            id = 10,
                            name = "Match",
                            iframe = "https://embed.example/10",
                        ),
                    ),
                ),
            ),
            fetchedAt = 123L,
            fromCache = true,
        )
        coEvery { streamsRepository.cachedOnce() } returns schedule
        val vm = viewModel()
        vm.iptvExport.test {
            assertEquals(SettingsViewModel.IptvExport.Idle, awaitItem())
            vm.exportIptvPlaylist()
            val ready = awaitItem() as SettingsViewModel.IptvExport.Ready
            assertEquals(1, ready.channelCount)
            assertEquals(123L, ready.fetchedAt)
            assertEquals(true, ready.m3u.startsWith("#EXTM3U"))
        }
    }

    @Test
    fun `iptv export without cache reports NoCache`() = runTest {
        coEvery { streamsRepository.cachedOnce() } returns null
        val vm = viewModel()
        vm.iptvExport.test {
            assertEquals(SettingsViewModel.IptvExport.Idle, awaitItem())
            vm.exportIptvPlaylist()
            assertEquals(SettingsViewModel.IptvExport.NoCache, awaitItem())
        }
    }
}