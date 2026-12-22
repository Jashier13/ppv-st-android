package st.ppvs.android.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import st.ppvs.android.data.repo.ThemeMode

/**
 * Vice City palette — neon-pink / cyan / sunset-orange over deep violet-black
 * (dark, the app's default mood) and a warm Miami-daytime light scheme.
 *
 * Role mapping: pink = primary (actions, LIVE, brand), cyan = secondary
 * (links, mentions, secondary chrome), orange = tertiary (VIP, countdown
 * warmth, accents). Surfaces step from near-black violet up through
 * purple-tinted containers so cards read as neon-lit, not grey.
 */
object ViceCity {
    // Brand / neon
    val NeonPink = Color(0xFFFF2E88)
    val NeonPinkDeep = Color(0xFFD81B60)
    val NeonCyan = Color(0xFF00E5FF)
    val NeonCyanDeep = Color(0xFF007C91)
    val SunsetOrange = Color(0xFFFF9E00)
    val SunsetOrangeDeep = Color(0xFFB25E00)
    val PalmPurple = Color(0xFF7B2FF7)
    val LivePink = Color(0xFFFF2E88)

    // Dark surfaces
    val Midnight = Color(0xFF0B0514)
    val DeepViolet = Color(0xFF12081F)
    val SurfaceViolet = Color(0xFF1A0F2E)
    val SurfaceVioletHigh = Color(0xFF2A1A45)

    // Light surfaces
    val MiamiCream = Color(0xFFFFF8E7)
    val MiamiPinkTint = Color(0xFFFFF1F6)
    val MiamiCyanTint = Color(0xFFE6FBFF)

    /** Orange → pink → purple: the Vice City sunset, for the brand wordmark. */
    val SunsetBrush: Brush
        get() = Brush.horizontalGradient(
            listOf(SunsetOrange, NeonPink, PalmPurple),
        )

    /** Pink → cyan diagonal: hero / selected-tab energy. */
    val NeonBrush: Brush
        get() = Brush.linearGradient(
            colors = listOf(NeonPink, PalmPurple, NeonCyan),
            start = Offset.Zero,
            end = Offset.Infinite,
        )

    /** Fades a poster into the dark background at its bottom edge. */
    val PosterScrim: Brush
        get() = Brush.verticalGradient(
            listOf(Color.Transparent, Color.Black.copy(alpha = 0.65f)),
        )
}

private val DarkColors = darkColorScheme(
    primary = ViceCity.NeonPink,
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF5C0033),
    onPrimaryContainer = Color(0xFFFFD6E8),
    secondary = ViceCity.NeonCyan,
    onSecondary = Color(0xFF00363D),
    secondaryContainer = Color(0xFF004D56),
    onSecondaryContainer = Color(0xFFA6F2FF),
    tertiary = ViceCity.SunsetOrange,
    onTertiary = Color(0xFF3D2400),
    tertiaryContainer = Color(0xFF4A2800),
    onTertiaryContainer = Color(0xFFFFDDB0),
    error = Color(0xFFFF6B81),
    onError = Color(0xFF4A0010),
    errorContainer = Color(0xFF5C1226),
    onErrorContainer = Color(0xFFFFD6DE),
    background = ViceCity.Midnight,
    onBackground = Color(0xFFF5EFFF),
    surface = ViceCity.SurfaceViolet,
    onSurface = Color(0xFFF5EFFF),
    surfaceVariant = ViceCity.SurfaceVioletHigh,
    onSurfaceVariant = Color(0xFFD8C8F0),
    surfaceContainerLowest = Color(0xFF08030E),
    surfaceContainerLow = Color(0xFF160A26),
    surfaceContainer = Color(0xFF1E1133),
    surfaceContainerHigh = Color(0xFF2A1A45),
    surfaceContainerHighest = Color(0xFF38235A),
    surfaceDim = Color(0xFF0B0514),
    surfaceBright = Color(0xFF38235A),
    surfaceTint = ViceCity.NeonPink,
    outline = Color(0xFF6B4A8F),
    outlineVariant = Color(0xFF3D2A5C),
    inverseSurface = Color(0xFFF5EFFF),
    inverseOnSurface = Color(0xFF1A0F2E),
    inversePrimary = ViceCity.NeonPinkDeep,
    scrim = Color(0xFF000000),
)

private val LightColors = lightColorScheme(
    primary = ViceCity.NeonPinkDeep,
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFD6E8),
    onPrimaryContainer = Color(0xFF5C0033),
    secondary = ViceCity.NeonCyanDeep,
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = ViceCity.MiamiCyanTint,
    onSecondaryContainer = Color(0xFF00363D),
    tertiary = ViceCity.SunsetOrangeDeep,
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFE0B2),
    onTertiaryContainer = Color(0xFF4A2800),
    error = Color(0xFFC2183A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFD6DE),
    onErrorContainer = Color(0xFF5C1226),
    background = ViceCity.MiamiCream,
    onBackground = Color(0xFF241433),
    surface = ViceCity.MiamiPinkTint,
    onSurface = Color(0xFF241433),
    surfaceVariant = Color(0xFFF3DFF0),
    onSurfaceVariant = Color(0xFF5A4A6B),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFF1F6),
    surfaceContainer = Color(0xFFF9E8F3),
    surfaceContainerHigh = Color(0xFFF3DFF0),
    surfaceContainerHighest = Color(0xFFEDD2E8),
    surfaceDim = Color(0xFFF3DFF0),
    surfaceBright = Color(0xFFFFFFFF),
    surfaceTint = ViceCity.NeonPinkDeep,
    outline = Color(0xFF8A6B9E),
    outlineVariant = Color(0xFFD9BFE0),
    inverseSurface = Color(0xFF241433),
    inverseOnSurface = Color(0xFFF5EFFF),
    inversePrimary = ViceCity.NeonPink,
)

private val ViceCityShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

/**
 * Default M3 type scale, but with the display/headline/title styles pushed to
 * ExtraBold/Bold — the retro-poster wordmark feel — without bundling a font
 * (system sans stays legible at small sizes; neon comes from color, not type).
 */
private val ViceCityTypography = Typography().run {
    copy(
        displayLarge = displayLarge.copy(fontWeight = FontWeight.ExtraBold),
        displayMedium = displayMedium.copy(fontWeight = FontWeight.ExtraBold),
        displaySmall = displaySmall.copy(fontWeight = FontWeight.ExtraBold),
        headlineLarge = headlineLarge.copy(fontWeight = FontWeight.ExtraBold),
        headlineMedium = headlineMedium.copy(fontWeight = FontWeight.ExtraBold),
        headlineSmall = headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
        titleLarge = titleLarge.copy(fontWeight = FontWeight.Bold),
        titleMedium = titleMedium.copy(fontWeight = FontWeight.Bold),
        titleSmall = titleSmall.copy(fontWeight = FontWeight.SemiBold),
        labelLarge = labelLarge.copy(fontWeight = FontWeight.SemiBold),
    )
}

/**
 * Umbral Theater theming — Vice City neon, dark-first, honoring the persisted
 * `dark`/`light`/`system` preference (same semantics as the site's
 * `nuxt-color-mode` localStorage value).
 */
@Composable
fun UmbralTheme(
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
        typography = ViceCityTypography,
        shapes = ViceCityShapes,
        content = content,
    )
}

/** Back-compat alias (pre-rename callers / previews). */
@Composable
fun PpvsTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit,
) = UmbralTheme(themeMode = themeMode, content = content)

/** Brand wordmark style: sunset gradient over the display type scale. */
val ViceCityBrandStyle: TextStyle
    get() = TextStyle(
        fontWeight = FontWeight.ExtraBold,
        brush = ViceCity.SunsetBrush,
    )
