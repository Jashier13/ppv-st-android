package st.ppvs.android.ui.navigation

import androidx.lifecycle.ViewModel
import st.ppvs.android.data.analytics.AnalyticsReporter
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

/**
 * Pageview tracking for navigation destinations (Phase 6 analytics — the
 * site's self-hosted Plausible). App-internal routes map to
 * `/android/...` paths so events land next to site traffic in the dashboard
 * without colliding with real site routes.
 */
@HiltViewModel
class NavTrackerViewModel @Inject constructor(
    private val analytics: AnalyticsReporter,
) : ViewModel() {

    fun track(route: String) {
        analytics.trackPageView(toAnalyticsPath(route))
    }

    internal fun toAnalyticsPath(route: String): String = when {
        route.startsWith("player/") -> "/android/player/${route.removePrefix("player/")}"
        route.isBlank() -> "/android/home"
        else -> "/android/$route"
    }
}