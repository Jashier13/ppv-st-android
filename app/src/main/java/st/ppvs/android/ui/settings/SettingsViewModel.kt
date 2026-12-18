package st.ppvs.android.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.crashlytics.FirebaseCrashlytics
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import st.ppvs.android.adblock.AdFilterEngine
import st.ppvs.android.data.export.M3uExporter
import st.ppvs.android.data.reminder.StreamReminderScheduler
import st.ppvs.android.data.repo.AuthRepository
import st.ppvs.android.data.repo.SettingsRepository
import st.ppvs.android.data.repo.StreamsRepository
import st.ppvs.android.data.repo.ThemeMode
import st.ppvs.android.domain.AuthUser
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val repository: SettingsRepository,
    /** Ad-blocking engine (Phase 4) — master switch + "report an ad" hook. */
    private val adFilter: AdFilterEngine,
    /** Schedule source for the IPTV playlist export (Phase 6). */
    private val streamsRepository: StreamsRepository,
    /** Auth state for the Settings account section (Phase 7). */
    private val authRepository: AuthRepository,
    /** Stream-start reminder reconciliation (settings toggle on/off). */
    private val reminderScheduler: StreamReminderScheduler,
) : ViewModel() {

    /** Logged-in user record, null when signed out (Phase 7). */
    val accountUser: StateFlow<AuthUser?> = authRepository.user
        .stateIn(viewModelScope, SharingStarted.Eagerly, authRepository.user.value)

    /** Default true until the preference loads — dark-first app. */
    val themeMode: StateFlow<ThemeMode> = repository.themeMode
        .stateIn(viewModelScope, SharingStarted.Eagerly, ThemeMode.SYSTEM)

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { repository.setThemeMode(mode) }
    }

    /** Ad blocking master switch (Phase 4). Default: on. */
    val adBlockEnabled: StateFlow<Boolean> = repository.adBlockEnabled
        .stateIn(viewModelScope, SharingStarted.Eagerly, true)

    fun setAdBlockEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setAdBlockEnabled(enabled)
            // Apply immediately; PpvsApplication re-applies on next start.
            adFilter.setEnabled(enabled)
        }
    }

    /**
     * "Report an ad": register a custom ABP-syntax rule (e.g. an ad host
     * observed in the embed) with the engine. Lands in the same custom filter
     * as the bundled ppv.st list.
     */
    fun reportAd(rule: String) {
        val trimmed = rule.trim()
        if (trimmed.isNotEmpty()) adFilter.reportAd(trimmed)
    }

    /**
     * Anonymous usage analytics (Phase 6 — pageviews to the site's Plausible
     * endpoint). Default: on; [st.ppvs.android.PpvsApplication] gates the
     * reporter live off [SettingsRepository.analyticsEnabled]. Crashlytics
     * collection follows the same switch (setAnalyticsEnabled below).
     */
    val analyticsEnabled: StateFlow<Boolean> = repository.analyticsEnabled
        .stateIn(viewModelScope, SharingStarted.Eagerly, true)

    fun setAnalyticsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setAnalyticsEnabled(enabled)
            // Crashlytics collection follows the same opt-out (About discloses
            // it). runCatching: plain-JVM tests have no Firebase app.
            runCatching {
                FirebaseCrashlytics.getInstance().setCrashlyticsCollectionEnabled(enabled)
            }
        }
    }

    /**
     * Stream-start reminders master switch. Default: on. Off cancels every
     * recorded reminder work request; on re-arms from the cached schedule
     * (no network round-trip needed).
     */
    val streamRemindersEnabled: StateFlow<Boolean> = repository.streamRemindersEnabled
        .stateIn(viewModelScope, SharingStarted.Eagerly, true)

    fun setStreamRemindersEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setStreamRemindersEnabled(enabled)
            if (enabled) reminderScheduler.resyncFromCache() else reminderScheduler.cancelAll()
        }
    }

    /**
     * "Followed stream is live now" notifications. Default: on; off cancels
     * every pending live notification and forgets the notified set.
     */
    val favoriteLiveNotificationsEnabled: StateFlow<Boolean> =
        repository.favoriteLiveNotificationsEnabled
            .stateIn(viewModelScope, SharingStarted.Eagerly, true)

    fun setFavoriteLiveNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setFavoriteLiveNotificationsEnabled(enabled)
            if (!enabled) reminderScheduler.cancelFavoriteLives()
        }
    }

    /** IPTV playlist (M3U) export state (Phase 6) — generated from the cached schedule. */
    sealed interface IptvExport {
        data object Idle : IptvExport
        data object Exporting : IptvExport

        /** [channelCount] = #EXTINF entries; [fetchedAt] = schedule cache age. */
        data class Ready(val m3u: String, val channelCount: Int, val fetchedAt: Long) : IptvExport
        data object NoCache : IptvExport
        data class Failed(val message: String) : IptvExport
    }

    private val _iptvExport = MutableStateFlow<IptvExport>(IptvExport.Idle)
    val iptvExport: StateFlow<IptvExport> = _iptvExport.asStateFlow()

    fun exportIptvPlaylist() {
        viewModelScope.launch {
            _iptvExport.value = IptvExport.Exporting
            _iptvExport.value = runCatching {
                val schedule = streamsRepository.cachedOnce()
                    ?: return@runCatching IptvExport.NoCache
                val m3u = M3uExporter.render(schedule)
                val channels = m3u.lineSequence().count { it.startsWith("#EXTINF") }
                IptvExport.Ready(m3u, channels, schedule.fetchedAt)
            }.getOrElse { IptvExport.Failed(it.message ?: "Export failed") }
        }
    }
}