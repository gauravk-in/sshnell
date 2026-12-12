package app.sshnell.terminal

import android.graphics.Color
import app.sshnell.ui.theme.Palettes
import app.sshnell.ui.theme.TermPalette
import com.termux.terminal.TerminalColors
import java.util.Properties

/** Applies the selected terminal palette to every emulator, open sessions included. */
object TerminalTheme {
    @Volatile var background: Int = Color.parseColor(Palettes.Nacht.terminal.background)
        private set
    private var appliedKey: String? = null

    fun install() = apply(Palettes.Nacht.terminal)

    fun apply(t: TermPalette) {
        val key = t.toString()
        if (key == appliedKey) return
        appliedKey = key
        val p = Properties()
        p["background"] = t.background
        p["foreground"] = t.foreground
        p["cursor"] = t.cursor
        t.ansi.forEachIndexed { i, c -> p["color$i"] = c }
        TerminalColors.COLOR_SCHEME.updateWith(p)
        background = Color.parseColor(t.background)
        SessionManager.sessions.value.forEach { s ->
            s.emulator.mColors.reset()
            s.onScreenUpdate?.invoke()
        }
    }
}
