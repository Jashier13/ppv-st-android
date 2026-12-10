package st.ppvs.android.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Dark-first palette (mirrors the site's dark UI). Refined in Phase 2/6.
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
 * Dark-first theming. The dark/light/system preference is persisted in Phase 2;
 * for now it follows the system.
 */
@Composable
fun PpvsTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content,
    )
}