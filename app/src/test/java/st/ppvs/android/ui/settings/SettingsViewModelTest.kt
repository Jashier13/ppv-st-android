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
import st.ppvs.android.data.repo.SettingsRepository
import st.ppvs.android.data.repo.ThemeMode

/**
 * Settings VM (Phase 4): the ad-block toggle persists AND applies to the
 * engine immediately; "report an ad" forwards the trimmed rule.
 */
class SettingsViewModelTest {

    private val repository = mockk<SettingsRepository>(relaxed = true)
    private val adFilter = mockk<AdFilterEngine>(relaxed = true)
    private val adBlockPref = MutableStateFlow(true)

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        every { repository.adBlockEnabled } returns adBlockPref
        every { repository.themeMode } returns MutableStateFlow(ThemeMode.DARK)
        // Persisted writes feed the preference flow, like DataStore does.
        coEvery { repository.setAdBlockEnabled(any()) } coAnswers {
            adBlockPref.value = firstArg()
        }
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel() = SettingsViewModel(repository, adFilter)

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
}