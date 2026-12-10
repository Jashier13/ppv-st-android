package st.ppvs.android.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import st.ppvs.android.data.repo.ThemeMode

// Dark-first palette (mirrors the site's dark UI). Refined in Phase 6 polish.
private val DarkColors = darkColorScheme(
    primary = Color(0xFF7C9CFF),
    secondary = Color(0xFFB9C6E0),
    background = Color(0xFF0E1116),
    surface = Color(0xFF161B22),
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF3B5BDB),
    secondary = Color(0xFF54617A),
)

/**
 * Dark-first theming honoring the persisted `dark`/`light`/`system` preference
 * (same semantics as the site's `nuxt-color-mode` localStorage value).
 */
@Composable
fun PpvsTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit,
) {
    val darkTheme = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content,
    )
}