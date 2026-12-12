package app.sshnell.ui.terminal

import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sshnell.terminal.KeyInput
import app.sshnell.terminal.ModState
import app.sshnell.terminal.Modifiers
import app.sshnell.terminal.SshTerminalSession
import app.sshnell.ui.theme.Brand
import app.sshnell.ui.theme.MonoFamily
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private sealed interface XKey {
    val label: String
    data class Code(override val label: String, val keyCode: Int, val repeat: Boolean = false) : XKey
    data class Ctrl(val letter: Char) : XKey { override val label = "^$letter" }
}

private val signalKeys: List<XKey> = listOf('C', 'D', 'Z', 'L', 'R').map { XKey.Ctrl(it) }

private val navKeys: List<XKey> = listOf(
    XKey.Code("HOME", KeyEvent.KEYCODE_MOVE_HOME),
    XKey.Code("END", KeyEvent.KEYCODE_MOVE_END),
    XKey.Code("PGUP", KeyEvent.KEYCODE_PAGE_UP, repeat = true),
    XKey.Code("PGDN", KeyEvent.KEYCODE_PAGE_DOWN, repeat = true),
    XKey.Code("DEL", KeyEvent.KEYCODE_FORWARD_DEL, repeat = true),
) + listOf('A', 'E', 'U', 'W').map { XKey.Ctrl(it) } +
    (1..12).map { XKey.Code("F$it", KeyEvent.KEYCODE_F1 + it - 1) }

/**
 * One scrollable row of hotkeys: composer toggle, Esc, Tab, sticky Ctrl/Alt, auto-repeating arrows,
 * common control signals (^C ^D ^Z ^L ^R), navigation keys, more readline shortcuts and F1-F12.
 * Symbols are left to the phone keyboard.
 */
@Composable
fun ExtraKeysBar(
    session: SshTerminalSession?,
    modifiers: Modifiers,
    composerOpen: Boolean,
    onToggleComposer: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(Brand.Surface)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 6.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        val w = Modifier.widthIn(min = 42.dp)
        KeyCap("", w, icon = Icons.Outlined.EditNote, accent = if (composerOpen) Brand.Mint else null, highlighted = composerOpen) { onToggleComposer() }
        KeyCap("ESC", w, small = true) { session?.let { KeyInput.sendKey(it, KeyEvent.KEYCODE_ESCAPE, modifiers) } }
        KeyCap("TAB", w, small = true) { session?.let { KeyInput.sendKey(it, KeyEvent.KEYCODE_TAB, modifiers) } }
        ModKey("CTRL", modifiers.ctrl, w) { modifiers.toggleCtrl() }
        ModKey("ALT", modifiers.alt, w) { modifiers.toggleAlt() }
        ArrowKey(Icons.AutoMirrored.Filled.KeyboardArrowLeft, w) { session?.let { KeyInput.sendKey(it, KeyEvent.KEYCODE_DPAD_LEFT, modifiers) } }
        ArrowKey(Icons.Filled.KeyboardArrowUp, w) { session?.let { KeyInput.sendKey(it, KeyEvent.KEYCODE_DPAD_UP, modifiers) } }
        ArrowKey(Icons.Filled.KeyboardArrowDown, w) { session?.let { KeyInput.sendKey(it, KeyEvent.KEYCODE_DPAD_DOWN, modifiers) } }
        ArrowKey(Icons.AutoMirrored.Filled.KeyboardArrowRight, w) { session?.let { KeyInput.sendKey(it, KeyEvent.KEYCODE_DPAD_RIGHT, modifiers) } }
        (signalKeys + navKeys).forEach { k ->
            KeyCap(
                label = k.label,
                modifier = w,
                small = true,
                accent = if (k is XKey.Ctrl) Brand.Sky else null,
                repeat = k is XKey.Code && k.repeat,
            ) {
                val s = session ?: return@KeyCap
                when (k) {
                    is XKey.Code -> KeyInput.sendKey(s, k.keyCode, modifiers)
                    is XKey.Ctrl -> s.sendText(String(Character.toChars(KeyInput.applyCtrl(k.letter.code))))
                }
            }
        }
    }
}

@Composable
private fun ModKey(label: String, state: ModState, modifier: Modifier, onClick: () -> Unit) {
    KeyCap(
        label = if (state == ModState.LOCKED) "$label•" else label,
        modifier = modifier,
        small = true,
        accent = if (state != ModState.OFF) Brand.Mint else null,
        highlighted = state != ModState.OFF,
        onClick = onClick,
    )
}

@Composable
private fun ArrowKey(icon: ImageVector, modifier: Modifier, onClick: () -> Unit) =
    KeyCap("", modifier, icon = icon, repeat = true, onClick = onClick)

@Composable
private fun KeyCap(
    label: String,
    modifier: Modifier = Modifier,
    small: Boolean = false,
    icon: ImageVector? = null,
    accent: Color? = null,
    highlighted: Boolean = false,
    repeat: Boolean = false,
    onClick: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val currentClick by rememberUpdatedState(onClick)
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier
            .height(40.dp)
            .clip(shape)
            .background(if (highlighted) (accent ?: Brand.Mint).copy(alpha = 0.22f) else Brand.SurfaceHighest)
            .border(1.dp, if (highlighted) (accent ?: Brand.Mint).copy(alpha = 0.6f) else Color.Transparent, shape)
            .pointerInput(repeat) {
                var repeated = false
                detectTapGestures(
                    // Fire on release so a horizontal scroll of the bar doesn't press keys.
                    onTap = {
                        if (!repeated) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            currentClick()
                        }
                    },
                    onPress = {
                        repeated = false
                        if (repeat) {
                            coroutineScope {
                                val job = launch {
                                    delay(380)
                                    repeated = true
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    while (true) { currentClick(); delay(45) }
                                }
                                tryAwaitRelease()
                                job.cancel()
                            }
                        }
                    },
                )
            }
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (icon != null) Icon(icon, null, tint = accent ?: Color(0xFFE6EBF1))
        else Text(
            label,
            color = accent ?: Color(0xFFE6EBF1),
            fontFamily = MonoFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = if (small) 12.sp else 16.sp,
            maxLines = 1,
        )
    }
}

