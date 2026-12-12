package app.sshnell.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object Brand {
    val Mint = Color(0xFF4FF0B4)
    val MintDeep = Color(0xFF14B883)
    val Ink = Color(0xFF0B0F14)
    val Surface = Color(0xFF121820)
    val SurfaceHigh = Color(0xFF18202A)
    val SurfaceHighest = Color(0xFF1F2935)
    val Outline = Color(0xFF2C3946)
    val Muted = Color(0xFF8B98A8)
    val Sky = Color(0xFF7AA7FF)
    val Coral = Color(0xFFFF6B6B)
    val Amber = Color(0xFFF5C66B)

    /** Accent colours users can pick for a host. */
    val hostColors = listOf(
        Color(0xFF4FF0B4), Color(0xFF7AA7FF), Color(0xFFC792EA), Color(0xFFF5C66B),
        Color(0xFFFF8A65), Color(0xFF4DD8E6), Color(0xFFFF6B9A), Color(0xFFB4E05A),
    )

    fun hostColor(index: Int): Color = hostColors[((index % hostColors.size) + hostColors.size) % hostColors.size]
}

private val scheme = darkColorScheme(
    primary = Brand.Mint,
    onPrimary = Color(0xFF00281A),
    primaryContainer = Color(0xFF0F3A2B),
    onPrimaryContainer = Brand.Mint,
    secondary = Brand.Sky,
    onSecondary = Color(0xFF0A1A33),
    secondaryContainer = Color(0xFF1C2A40),
    onSecondaryContainer = Color(0xFFD5E2FF),
    tertiary = Brand.Amber,
    background = Brand.Ink,
    onBackground = Color(0xFFE6EBF1),
    surface = Brand.Ink,
    onSurface = Color(0xFFE6EBF1),
    surfaceVariant = Brand.SurfaceHigh,
    onSurfaceVariant = Brand.Muted,
    surfaceContainerLowest = Brand.Ink,
    surfaceContainerLow = Brand.Surface,
    surfaceContainer = Brand.Surface,
    surfaceContainerHigh = Brand.SurfaceHigh,
    surfaceContainerHighest = Brand.SurfaceHighest,
    outline = Brand.Outline,
    outlineVariant = Color(0xFF222C37),
    error = Brand.Coral,
    onError = Color(0xFF330808),
)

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

@Composable
fun SshnellTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, typography = typography, content = content)
}
