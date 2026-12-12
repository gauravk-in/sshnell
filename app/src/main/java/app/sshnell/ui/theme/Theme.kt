package app.sshnell.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import app.sshnell.data.Repository

val LocalPalette = staticCompositionLocalOf { Palettes.Nacht }

/** Theme-aware brand colours. Read them inside composables. */
object Brand {
    val Mint: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.accent
    val Ink: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.ink
    val Surface: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.surface
    val SurfaceHigh: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.surfaceHigh
    val SurfaceHighest: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.surfaceHighest
    val Outline: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.outline
    val Muted: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.muted
    val Text: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.text
    val Sky: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.sky
    val Coral: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.coral
    val Amber: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.amber

    /** Accent colours users can pick for a host. */
    val hostColors = listOf(
        Color(0xFF4FF0B4), Color(0xFF7AA7FF), Color(0xFFC792EA), Color(0xFFF5C66B),
        Color(0xFFFF8A65), Color(0xFF4DD8E6), Color(0xFFFF6B9A), Color(0xFFB4E05A),
    )

    /** Deeper versions of [hostColors] that stay readable on light themes. */
    private val hostColorsLight = listOf(
        Color(0xFF0A9466), Color(0xFF2F6FE0), Color(0xFF8E3BB8), Color(0xFFA86A00),
        Color(0xFFD0521F), Color(0xFF0E8A9A), Color(0xFFC92C6B), Color(0xFF5E8A12),
    )

    private fun idx(index: Int) = ((index % hostColors.size) + hostColors.size) % hostColors.size

    @Composable
    @ReadOnlyComposable
    fun hostColor(index: Int): Color =
        if (LocalPalette.current.isLight) hostColorsLight[idx(index)] else hostColors[idx(index)]
}

val MonoFamily = FontFamily.Monospace

private val typography = Typography().let { t ->
    t.copy(
        headlineLarge = t.headlineLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
        headlineMedium = t.headlineMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.25).sp),
        titleLarge = t.titleLarge.copy(fontWeight = FontWeight.SemiBold),
        titleMedium = t.titleMedium.copy(fontWeight = FontWeight.SemiBold),
        labelSmall = TextStyle(fontFamily = MonoFamily, fontSize = 11.sp),
    )
}

fun colorSchemeFor(p: AppPalette): ColorScheme {
    val onAccent = p.ink
    return if (p.isLight) lightColorScheme(
        primary = p.accent, onPrimary = Color.White,
        primaryContainer = p.accent.copy(alpha = 0.14f).compositeOver(p.surface), onPrimaryContainer = p.accent,
        secondary = p.sky, onSecondary = Color.White,
        secondaryContainer = p.sky.copy(alpha = 0.14f).compositeOver(p.surface), onSecondaryContainer = p.text,
        tertiary = p.amber,
        background = p.ink, onBackground = p.text,
        surface = p.ink, onSurface = p.text,
        surfaceVariant = p.surfaceHigh, onSurfaceVariant = p.muted,
        surfaceContainerLowest = p.surface, surfaceContainerLow = p.surface, surfaceContainer = p.surface,
        surfaceContainerHigh = p.surface, surfaceContainerHighest = p.surfaceHigh,
        outline = p.outline, outlineVariant = p.surfaceHighest,
        error = p.coral, onError = Color.White,
    ) else darkColorScheme(
        primary = p.accent, onPrimary = onAccent,
        primaryContainer = p.accent.copy(alpha = 0.18f).compositeOver(p.ink), onPrimaryContainer = p.accent,
        secondary = p.sky, onSecondary = onAccent,
        secondaryContainer = p.sky.copy(alpha = 0.18f).compositeOver(p.ink), onSecondaryContainer = p.text,
        tertiary = p.amber,
        background = p.ink, onBackground = p.text,
        surface = p.ink, onSurface = p.text,
        surfaceVariant = p.surfaceHigh, onSurfaceVariant = p.muted,
        surfaceContainerLowest = p.ink, surfaceContainerLow = p.surface, surfaceContainer = p.surface,
        surfaceContainerHigh = p.surfaceHigh, surfaceContainerHighest = p.surfaceHighest,
        outline = p.outline, outlineVariant = p.surfaceHighest,
        error = p.coral, onError = onAccent,
    )
}

private fun Color.compositeOver(bg: Color): Color {
    val a = alpha
    return Color(
        red = red * a + bg.red * (1 - a),
        green = green * a + bg.green * (1 - a),
        blue = blue * a + bg.blue * (1 - a),
        alpha = 1f,
    )
}

/** The palette chosen in Settings (or the system's light/dark choice). */
@Composable
fun currentPalette(): AppPalette {
    val context = LocalContext.current
    val repo = remember { Repository.get(context) }
    val data by repo.data.collectAsState()
    return Palettes.resolve(data.settings.themeId, isSystemInDarkTheme())
}

@Composable
fun SshnellTheme(content: @Composable () -> Unit) {
    val palette = currentPalette()
    val scheme = remember(palette) { colorSchemeFor(palette) }
    CompositionLocalProvider(LocalPalette provides palette) {
        MaterialTheme(colorScheme = scheme, typography = typography, content = content)
    }
}
