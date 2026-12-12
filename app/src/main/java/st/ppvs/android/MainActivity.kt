package st.ppvs.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.AndroidEntryPoint
import st.ppvs.android.data.repo.ThemeMode
import st.ppvs.android.ui.navigation.PpvsNavHost
import st.ppvs.android.ui.theme.PpvsTheme
import javax.inject.Inject

/**
 * Single-activity Compose navigation shell (Phase 0/2).
 * All screens live inside [PpvsNavHost]; theme mode comes from the persisted
 * dark/light/system preference (DataStore, mirrors `nuxt-color-mode`).
 */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var settingsRepository: st.ppvs.android.data.repo.SettingsRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        // Phase 6: system-faithful splash (androidx core-splashscreen). The
        // manifest theme is Theme.Ppvs.Splash; this hands over to the real
        // theme (postSplashScreenTheme) once the first composition is ready.
        installSplashScreen()
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            val themeMode = settingsRepository.themeMode
                .collectAsStateWithLifecycle(initialValue = ThemeMode.SYSTEM).value
            PpvsTheme(themeMode = themeMode) {
                PpvsNavHost()
            }
        }
    }
}