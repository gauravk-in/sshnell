package app.sshnell.terminal

import android.view.KeyEvent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.termux.terminal.KeyHandler

enum class ModState { OFF, ONCE, LOCKED }

/** Sticky Ctrl/Alt modifiers driven by the extra-keys bar. Tap = next key only, double tap = lock. */
class Modifiers {
    var ctrl by mutableStateOf(ModState.OFF)
    var alt by mutableStateOf(ModState.OFF)

    fun toggleCtrl() { ctrl = next(ctrl) }
    fun toggleAlt() { alt = next(alt) }

    private fun next(s: ModState) = when (s) {
        ModState.OFF -> ModState.ONCE
        ModState.ONCE -> ModState.LOCKED
        ModState.LOCKED -> ModState.OFF
    }

    /** Reads modifiers for one key press, clearing one-shot ones. */
    fun consume(): Pair<Boolean, Boolean> {
        val c = ctrl != ModState.OFF
        val a = alt != ModState.OFF
        if (ctrl == ModState.ONCE) ctrl = ModState.OFF
        if (alt == ModState.ONCE) alt = ModState.OFF
        return c to a
    }
}

object KeyInput {

    /** Applies Ctrl to a code point the way xterm does (Ctrl-A = 1, Ctrl-[ = Esc, ...). */
    fun applyCtrl(codePoint: Int): Int = when (codePoint) {
        in 'a'.code..'z'.code -> codePoint - 'a'.code + 1
        in 'A'.code..'Z'.code -> codePoint - 'A'.code + 1
        ' '.code, '2'.code, '@'.code -> 0
        '['.code, '3'.code -> 27
        '\\'.code, '4'.code -> 28
        ']'.code, '5'.code -> 29
        '^'.code, '6'.code -> 30
        '_'.code, '7'.code, '/'.code -> 31
        '8'.code, '?'.code -> 127
        else -> codePoint
    }

    /** Types a code point into the session honouring sticky modifiers. */
    fun typeCodePoint(session: SshTerminalSession, codePoint: Int, modifiers: Modifiers?, ctrlFromEvent: Boolean = false, altFromEvent: Boolean = false) {
        val (ctrlSticky, altSticky) = modifiers?.consume() ?: (false to false)
        var cp = codePoint
        if (cp == '\n'.code) cp = '\r'.code
        if (ctrlSticky || ctrlFromEvent) cp = applyCtrl(cp)
        cp = when (cp) {
            0x02DC -> '~'.code
            0x02CB -> '`'.code
            0x02C6 -> '^'.code
            else -> cp
        }
        session.sendCodePoint(cp, altSticky || altFromEvent)
    }

    /** Sends a special key (arrows, Esc, Tab, F-keys...) using xterm encodings, honouring modifiers. */
    fun sendKey(session: SshTerminalSession, keyCode: Int, modifiers: Modifiers?, extraMod: Int = 0) {
        val (ctrl, alt) = modifiers?.consume() ?: (false to false)
        var mod = extraMod
        if (ctrl) mod = mod or KeyHandler.KEYMOD_CTRL
        if (alt) mod = mod or KeyHandler.KEYMOD_ALT
        val emu = session.emulator
        val code = KeyHandler.getCode(keyCode, mod, emu.isCursorKeysApplicationMode, emu.isKeypadApplicationMode) ?: return
        if (keyCode == KeyEvent.KEYCODE_TAB || keyCode == KeyEvent.KEYCODE_ENTER || keyCode == KeyEvent.KEYCODE_DEL) {
            session.sendText(code)
        } else {
            session.sendKeySequence(code)
        }
    }
}
