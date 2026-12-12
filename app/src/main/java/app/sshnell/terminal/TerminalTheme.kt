package app.sshnell.terminal

import com.termux.terminal.TerminalColors
import java.util.Properties

/** SSHnell's terminal palette ("Nachtfahrt"), applied to every emulator. */
object TerminalTheme {
    const val background = 0xFF0B0F14.toInt()
    const val foreground = 0xFFD8DEE9.toInt()
    const val cursor = 0xFF4FF0B4.toInt()

    private val ansi = listOf(
        "#1b2129", "#ff6b6b", "#4fe0a0", "#f5c66b", "#5aa9ff", "#c792ea", "#4dd8e6", "#c8d0da",
        "#4a5563", "#ff8a8a", "#7df0be", "#ffd98a", "#85c1ff", "#ddb3ff", "#85eaf2", "#f4f7fa",
    )

    fun install() {
        val p = Properties()
        p["background"] = "#0b0f14"
        p["foreground"] = "#d8dee9"
        p["cursor"] = "#4ff0b4"
        ansi.forEachIndexed { i, c -> p["color$i"] = c }
        TerminalColors.COLOR_SCHEME.updateWith(p)
    }
}
