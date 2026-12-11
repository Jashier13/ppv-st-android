package st.ppvs.android.adblock

import androidx.arch.core.executor.ArchTaskExecutor
import androidx.arch.core.executor.TaskExecutor
import androidx.lifecycle.MutableLiveData
import io.github.edsuns.adfilter.AdFilter
import io.github.edsuns.adfilter.CustomFilter
import io.github.edsuns.adfilter.FilterResult
import io.github.edsuns.adfilter.FilterViewModel
import io.mockk.every
import io.mockk.justRun
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

/**
 * [EdsunsAdFilterEngine] against a mocked library [AdFilter]: delegation,
 * idempotent custom-rule seeding, master switch, and the "never crash the
 * player" degradation contract (every entry point is runCatching-wrapped).
 */
class EdsunsAdFilterEngineTest {

    private val adFilter = mockk<AdFilter>()
    private val viewModel = mockk<FilterViewModel>()
    private val customFilter = mockk<CustomFilter>(relaxed = true)

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        // LiveData.setValue asserts the main thread via ArchTaskExecutor;
        // on a plain JVM there is no Looper (returnDefaultValues makes
        // Looper.getMainLooper() null), so the assertion would fail and the
        // engine's runCatching would swallow it. Force "always main thread".
        ArchTaskExecutor.getInstance().setDelegate(object : TaskExecutor() {
            override fun executeOnDiskIO(runnable: Runnable) = runnable.run()
            override fun postToMainThread(runnable: Runnable) = runnable.run()
            override fun isMainThread(): Boolean = true
        })
        every { adFilter.viewModel } returns viewModel
        every { adFilter.customFilter } returns customFilter
    }

    @AfterEach
    fun tearDown() {
        ArchTaskExecutor.getInstance().setDelegate(null)
        Dispatchers.resetMain()
    }

    private fun engine() = EdsunsAdFilterEngine(adFilter)

    @Test
    fun `shouldIntercept delegates to the library's shouldBlock flag`() {
        every {
            adFilter.shouldIntercept("https://ads.example/x.png", "https://embed.example/", null)
        } returns FilterResult("||ads.example^", "https://ads.example/x.png", null, true)
        every {
            adFilter.shouldIntercept("https://ok.example/y.png", "https://embed.example/", null)
        } returns FilterResult(null, "https://ok.example/y.png", null, false)

        val engine = engine()
        assertTrue(engine.shouldIntercept("https://ads.example/x.png", "https://embed.example/"))
        assertFalse(engine.shouldIntercept("https://ok.example/y.png", "https://embed.example/"))
    }

    @Test
    fun `shouldIntercept degrades to false when the engine throws`() {
        every {
            adFilter.shouldIntercept(any(), any(), any())
        } throws UnsatisfiedLinkError("native lib missing")

        assertFalse(engine().shouldIntercept("https://ads.example/x.png", "https://embed.example/"))
    }

    @Test
    fun `addCustomRules appends only fresh rules, flushes, and enables the custom filter`() {
        every { customFilter.contains("||old.example^") } returns true
        every { customFilter.contains("||new.example^") } returns false
        justRun { viewModel.enableCustomFilter() }

        engine().addCustomRules(listOf("||old.example^", "||new.example^", "  "))

        verify(exactly = 0) { customFilter.append("||old.example^") }
        verify(exactly = 1) { customFilter.append("||new.example^") }
        verify(exactly = 0) { customFilter.append("  ") } // blank skipped
        verify(exactly = 1) { customFilter.flush() }
        verify(exactly = 1) { viewModel.enableCustomFilter() }
    }

    @Test
    fun `addCustomRules with nothing fresh does not flush`() {
        every { customFilter.contains(any()) } returns true

        engine().addCustomRules(listOf("||old.example^"))

        verify(exactly = 0) { customFilter.flush() }
    }

    @Test
    fun `setEnabled drives the library master switch`() {
        val enabled = MutableLiveData(true)
        every { viewModel.isEnabled } returns enabled

        engine().setEnabled(false)

        assertEquals(false, enabled.value)
    }

    @Test
    fun `performScript never throws and reaches the library`() = runTest {
        every { adFilter.performScript(any(), any()) } throws RuntimeException("broken rule")
        // Unconfined scope: the engine's script hop runs synchronously here.
        val engine = EdsunsAdFilterEngine(adFilter, CoroutineScope(Dispatchers.Unconfined))

        engine.performScript(null, "https://embed.example/")
        // No exception escaped; the library was still invoked.
        verify(exactly = 1) { adFilter.performScript(null, "https://embed.example/") }
    }

    @Test
    fun `reportAd lands in the custom filter as a single rule`() {
        every { customFilter.contains("||reported.example^") } returns false
        justRun { viewModel.enableCustomFilter() }

        engine().reportAd("||reported.example^")

        verify(exactly = 1) { customFilter.append("||reported.example^") }
        verify(exactly = 1) { customFilter.flush() }
    }
}