package app.sshnell.ui.theme

import androidx.compose.ui.graphics.Color

/** Terminal colours: background, foreground, cursor and the 16 ANSI colours. */
data class TermPalette(
    val background: String,
    val foreground: String,
    val cursor: String,
    val ansi: List<String>,
)

/** A complete SSHnell look: app chrome plus a matching terminal palette. */
data class AppPalette(
    val id: String,
    val name: String,
    val isLight: Boolean,
    val ink: Color,            // page background (and text on accent buttons)
    val surface: Color,
    val surfaceHigh: Color,
    val surfaceHighest: Color,
    val outline: Color,
    val muted: Color,
    val text: Color,
    val accent: Color,
    val sky: Color,
    val coral: Color,
    val amber: Color,
    val terminal: TermPalette,
)

object Palettes {
    val Nacht = AppPalette(
        id = "nacht", name = "Nacht", isLight = false,
        ink = Color(0xFF0B0F14), surface = Color(0xFF121820), surfaceHigh = Color(0xFF18202A),
        surfaceHighest = Color(0xFF1F2935), outline = Color(0xFF2C3946), muted = Color(0xFF8B98A8),
        text = Color(0xFFE6EBF1), accent = Color(0xFF4FF0B4), sky = Color(0xFF7AA7FF),
        coral = Color(0xFFFF6B6B), amber = Color(0xFFF5C66B),
        terminal = TermPalette(
            "#0b0f14", "#d8dee9", "#4ff0b4",
            listOf(
                "#1b2129", "#ff6b6b", "#4fe0a0", "#f5c66b", "#5aa9ff", "#c792ea", "#4dd8e6", "#c8d0da",
                "#4a5563", "#ff8a8a", "#7df0be", "#ffd98a", "#85c1ff", "#ddb3ff", "#85eaf2", "#f4f7fa",
            ),
        ),
    )

    val Ozean = AppPalette(
        id = "ozean", name = "Ozean", isLight = false,
        ink = Color(0xFF0A1424), surface = Color(0xFF101C30), surfaceHigh = Color(0xFF16243C),
        surfaceHighest = Color(0xFF1D2E4A), outline = Color(0xFF2A3D5C), muted = Color(0xFF8EA2BD),
        text = Color(0xFFE3ECF8), accent = Color(0xFF6FB8FF), sky = Color(0xFF4FF0B4),
        coral = Color(0xFFFF7A85), amber = Color(0xFFFFCB6B),
        terminal = TermPalette(
            "#0a1424", "#d6e4f5", "#6fb8ff",
            listOf(
                "#16233a", "#ff7a85", "#5fe3b0", "#ffcb6b", "#6fb8ff", "#b99cff", "#56d6f0", "#c3d2e6",
                "#4a5c78", "#ff9aa3", "#8af0c8", "#ffdb94", "#9ccfff", "#d0bdff", "#8ce6f7", "#f2f7fd",
            ),
        ),
    )

    val Graphit = AppPalette(
        id = "graphit", name = "Graphit", isLight = false,
        ink = Color(0xFF121212), surface = Color(0xFF1A1A1A), surfaceHigh = Color(0xFF222222),
        surfaceHighest = Color(0xFF2B2B2B), outline = Color(0xFF383838), muted = Color(0xFF9A9A9A),
        text = Color(0xFFEDEDED), accent = Color(0xFFF5C66B), sky = Color(0xFF8AB4F8),
        coral = Color(0xFFFF7366), amber = Color(0xFFF5C66B),
        terminal = TermPalette(
            "#141414", "#e4e4e4", "#f5c66b",
            listOf(
                "#242424", "#ff7366", "#9ad46b", "#f5c66b", "#7fa8f5", "#d39bf0", "#6ccfc4", "#cfcfcf",
                "#5a5a5a", "#ff958a", "#b5e690", "#ffd98f", "#a5c3fa", "#e3bbf7", "#93e0d7", "#fafafa",
            ),
        ),
    )

    val Tag = AppPalette(
        id = "tag", name = "Tag", isLight = true,
        ink = Color(0xFFF6F8FA), surface = Color(0xFFFFFFFF), surfaceHigh = Color(0xFFEEF2F5),
        surfaceHighest = Color(0xFFE3E9EE), outline = Color(0xFFD0D8E0), muted = Color(0xFF5E6B7A),
        text = Color(0xFF121820), accent = Color(0xFF0A9466), sky = Color(0xFF2F6FE0),
        coral = Color(0xFFD93F3F), amber = Color(0xFFB7791F),
        terminal = TermPalette(
            "#fbfcfd", "#1e2630", "#0a9466",
            listOf(
                "#1e2630", "#c8312f", "#1a8f55", "#a86a00", "#2459c9", "#8e3bb8", "#0e8a9a", "#6b7785",
                "#5e6b7a", "#e04b49", "#22a866", "#c58410", "#3a73e8", "#a653d1", "#14a2b4", "#a8b3be",
            ),
        ),
    )

    val Sand = AppPalette(
        id = "sand", name = "Sand", isLight = true,
        ink = Color(0xFFF7F1E6), surface = Color(0xFFFFFBF3), surfaceHigh = Color(0xFFF0E7D7),
        surfaceHighest = Color(0xFFE7DCC8), outline = Color(0xFFD8CBB4), muted = Color(0xFF7A6E60),
        text = Color(0xFF2E261E), accent = Color(0xFFC2571A), sky = Color(0xFF2F5FA8),
        coral = Color(0xFFB8382E), amber = Color(0xFFA0670A),
        terminal = TermPalette(
            "#fbf6ec", "#3a3128", "#c2571a",
            listOf(
                "#3a3128", "#b8382e", "#4f7f1f", "#a0670a", "#2f5fa8", "#8b4a9c", "#1e7f7a", "#7a6e60",
                "#6e6253", "#d1503f", "#649a2a", "#be8215", "#4677c2", "#a562b6", "#2a9a93", "#a59886",
            ),
        ),
    )

    val Nebel = AppPalette(
        id = "nebel", name = "Nebel", isLight = true,
        ink = Color(0xFFF3F1F8), surface = Color(0xFFFFFFFF), surfaceHigh = Color(0xFFEAE6F3),
        surfaceHighest = Color(0xFFDFD9EE), outline = Color(0xFFCFC7E3), muted = Color(0xFF6A6280),
        text = Color(0xFF1D1830), accent = Color(0xFF6C4BD8), sky = Color(0xFF1F8A9E),
        coral = Color(0xFFC93D5B), amber = Color(0xFF9E6A0C),
        terminal = TermPalette(
            "#fbfaff", "#241f38", "#6c4bd8",
            listOf(
                "#241f38", "#c93d5b", "#2c8c5a", "#9e6a0c", "#3d5fd1", "#6c4bd8", "#1f8a9e", "#6e6886",
                "#57506e", "#e05674", "#38a56c", "#b8820f", "#5778e6", "#8466ea", "#28a3b8", "#a7a1bd",
            ),
        ),
    )

    val all = listOf(Nacht, Ozean, Graphit, Tag, Sand, Nebel)

    fun byId(id: String): AppPalette? = all.firstOrNull { it.id == id }

    /** Resolves the saved theme id, mapping "system" to Nacht (dark) or Tag (light). */
    fun resolve(id: String, systemDark: Boolean): AppPalette =
        byId(id) ?: if (systemDark) Nacht else Tag
}
