package st.ppvs.android.ui.navigation

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import st.ppvs.android.data.analytics.AnalyticsReporter

private class NoOpAnalytics : AnalyticsReporter {
    override fun setEnabled(enabled: Boolean) = Unit
    override fun trackPageView(path: String) = Unit
}

/** Phase 6 analytics — app routes map to `/android/...` Plausible paths. */
class NavTrackerPathTest {

    private val tracker = NavTrackerViewModel(analytics = NoOpAnalytics())

    @Test
    fun `top-level routes map under android home`() {
        assertEquals("/android/home", tracker.toAnalyticsPath("home"))
        assertEquals("/android/streams", tracker.toAnalyticsPath("streams"))
        assertEquals("/android/settings", tracker.toAnalyticsPath("settings"))
    }

    @Test
    fun `player routes keep the stream id`() {
        assertEquals("/android/player/18172", tracker.toAnalyticsPath("player/18172"))
    }

    @Test
    fun `blank route falls back to home`() {
        assertEquals("/android/home", tracker.toAnalyticsPath(""))
    }
}