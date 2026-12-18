package st.ppvs.android.data.repo

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** Mirrors the site's `localStorage["nuxt-color-mode"]` values: dark/light/system. */
enum class ThemeMode(val stored: String) {
    DARK("dark"),
    LIGHT("light"),
    SYSTEM("system");

    companion object {
        fun from(stored: String?): ThemeMode =
            entries.firstOrNull { it.stored == stored } ?: SYSTEM
    }
}

private val Context.prefsDataStore by preferencesDataStore(name = "ppvs_prefs")

/**
 * Local preferences. v1 holds only the color-mode preference; keep additions
 * here rather than sprinkling SharedPreferences around.
 */
@Singleton
class SettingsRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    private val themeModeKey = stringPreferencesKey("nuxt-color-mode")
    private val adBlockEnabledKey = booleanPreferencesKey("adblock-enabled")
    private val analyticsEnabledKey = booleanPreferencesKey("analytics-enabled")
    private val streamRemindersEnabledKey = booleanPreferencesKey("stream-reminders-enabled")
    private val scheduledReminderIdsKey = stringSetPreferencesKey("reminder-scheduled-streams")
    private val favoriteLiveNotificationsEnabledKey =
        booleanPreferencesKey("favorite-live-notifications-enabled")
    private val favoriteLiveNotifiedIdsKey = stringSetPreferencesKey("favorite-live-notified-streams")

    val themeMode: Flow<ThemeMode> = context.prefsDataStore.data.map { prefs ->
        ThemeMode.from(prefs[themeModeKey])
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.prefsDataStore.edit { prefs -> prefs[themeModeKey] = mode.stored }
    }

    /** Ad blocking master switch (Phase 4). Default: on. */
    val adBlockEnabled: Flow<Boolean> = context.prefsDataStore.data.map { prefs ->
        prefs[adBlockEnabledKey] ?: true
    }

    suspend fun setAdBlockEnabled(enabled: Boolean) {
        context.prefsDataStore.edit { prefs -> prefs[adBlockEnabledKey] = enabled }
    }

    /**
     * Anonymous usage analytics (Phase 6 — pageviews to the site's Plausible
     * endpoint). Default: on, mirroring the site's own auto-pageview posture;
     * self-hosted, no IDs/cookies, opt-out here.
     */
    val analyticsEnabled: Flow<Boolean> = context.prefsDataStore.data.map { prefs ->
        prefs[analyticsEnabledKey] ?: true
    }

    suspend fun setAnalyticsEnabled(enabled: Boolean) {
        context.prefsDataStore.edit { prefs -> prefs[analyticsEnabledKey] = enabled }
    }

    /**
     * Stream-start reminders (WorkManager one-shot notifications ~15 min
     * before `starts_at`). Default: on. [StreamReminderScheduler] gates its
     * sync on this; toggling off cancels the recorded reminders.
     */
    val streamRemindersEnabled: Flow<Boolean> = context.prefsDataStore.data.map { prefs ->
        prefs[streamRemindersEnabledKey] ?: true
    }

    suspend fun setStreamRemindersEnabled(enabled: Boolean) {
        context.prefsDataStore.edit { prefs -> prefs[streamRemindersEnabledKey] = enabled }
    }

    /**
     * Stream ids with a pending reminder work request — scheduler state, kept
     * here so DataStore access stays in one place. Lets [cancelAll] cancel
     * precisely instead of `cancelAllWork()` (which would also drop the
     * ad-filter engine's periodic work).
     */
    val scheduledReminderIds: Flow<Set<Long>> = context.prefsDataStore.data.map { prefs ->
        prefs[scheduledReminderIdsKey].orEmpty().mapNotNull { it.toLongOrNull() }.toSet()
    }

    suspend fun setScheduledReminderIds(ids: Set<Long>) {
        context.prefsDataStore.edit { prefs ->
            prefs[scheduledReminderIdsKey] = ids.map { it.toString() }.toSet()
        }
    }

    /**
     * "Followed stream is live now" notifications. Default: on. Separate
     * from [streamRemindersEnabled] — those fire *before* a scheduled start,
     * these fire *when a favorite is airing* (including always-live feeds).
     */
    val favoriteLiveNotificationsEnabled: Flow<Boolean> =
        context.prefsDataStore.data.map { prefs ->
            prefs[favoriteLiveNotificationsEnabledKey] ?: true
        }

    suspend fun setFavoriteLiveNotificationsEnabled(enabled: Boolean) {
        context.prefsDataStore.edit { prefs ->
            prefs[favoriteLiveNotificationsEnabledKey] = enabled
        }
    }

    /**
     * Favorite stream ids already notified for the current live episode —
     * scheduler state, so a stream notifies once per episode and re-arms
     * after it goes offline and returns (see [st.ppvs.android.domain.FavoriteLivePlanner]).
     */
    val favoriteLiveNotifiedIds: Flow<Set<Long>> = context.prefsDataStore.data.map { prefs ->
        prefs[favoriteLiveNotifiedIdsKey].orEmpty().mapNotNull { it.toLongOrNull() }.toSet()
    }

    suspend fun setFavoriteLiveNotifiedIds(ids: Set<Long>) {
        context.prefsDataStore.edit { prefs ->
            prefs[favoriteLiveNotifiedIdsKey] = ids.map { it.toString() }.toSet()
        }
    }
}