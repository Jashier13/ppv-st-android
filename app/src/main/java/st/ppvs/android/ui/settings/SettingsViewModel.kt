package st.ppvs.android.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import st.ppvs.android.adblock.AdFilterEngine
import st.ppvs.android.data.repo.SettingsRepository
import st.ppvs.android.data.repo.ThemeMode
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val repository: SettingsRepository,
    /** Ad-blocking engine (Phase 4) — master switch + "report an ad" hook. */
    private val adFilter: AdFilterEngine,
) : ViewModel() {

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
}