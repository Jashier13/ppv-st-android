package st.ppvs.android.data.repo

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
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
}