package app.sshnell.ui.terminal

import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
    data class Text(override val label: String, val text: String = label) : XKey
    data class Code(override val label: String, val keyCode: Int) : XKey
    data class Ctrl(val letter: Char) : XKey { override val label = "^$letter" }
}

private val scrollKeys: List<XKey> = buildList {
    listOf('C', 'D', 'Z', 'L', 'R', 'A', 'E', 'W').forEach { add(XKey.Ctrl(it)) }
    listOf("|", "~", "/", "-", "_", ":", ";", "\"", "'", "`", "$", "&", "*", ">", "<", "{", "}", "[", "]", "(", ")", "=", "\\", "!", "#", "@", "%", "^", "+", "?", ".")
        .forEach { add(XKey.Text(it)) }
    add(XKey.Code("HOME", KeyEvent.KEYCODE_MOVE_HOME))
    add(XKey.Code("END", KeyEvent.KEYCODE_MOVE_END))
    add(XKey.Code("PGUP", KeyEvent.KEYCODE_PAGE_UP))
    add(XKey.Code("PGDN", KeyEvent.KEYCODE_PAGE_DOWN))
    add(XKey.Code("DEL", KeyEvent.KEYCODE_FORWARD_DEL))
    add(XKey.Code("INS", KeyEvent.KEYCODE_INSERT))
    (1..12).forEach { add(XKey.Code("F$it", KeyEvent.KEYCODE_F1 + it - 1)) }
}

/**
 * Two-row key bar: a scrollable strip of control shortcuts, shell symbols, navigation and F-keys,
 * and a fixed row with Esc, Tab, sticky Ctrl/Alt, auto-repeating arrows and the composer toggle.
 */
@Composable
fun ExtraKeysBar(
    session: SshTerminalSession?,
    modifiers: Modifiers,
    composerOpen: Boolean,
    onToggleComposer: () -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().background(Brand.Surface).padding(horizontal = 6.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            scrollKeys.forEach { k ->
                KeyCap(
                    label = k.label,
                    modifier = Modifier.widthIn(min = 40.dp),
                    small = k.label.length > 2,
                    accent = if (k is XKey.Ctrl) Brand.Sky else null,
                    repeat = k is XKey.Code,
                ) {
                    val s = session ?: return@KeyCap
                    when (k) {
                        is XKey.Text -> KeyInput.typeCodePoint(s, k.text.codePointAt(0), modifiers)
                        is XKey.Code -> KeyInput.sendKey(s, k.keyCode, modifiers)
                        is XKey.Ctrl -> s.sendText(String(Character.toChars(KeyInput.applyCtrl(k.letter.code))))
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            KeyCap("ESC", Modifier.weight(1.1f), small = true) { session?.let { KeyInput.sendKey(it, KeyEvent.KEYCODE_ESCAPE, modifiers) } }
            KeyCap("TAB", Modifier.weight(1.1f), small = true) { session?.let { KeyInput.sendKey(it, KeyEvent.KEYCODE_TAB, modifiers) } }
            ModKey("CTRL", modifiers.ctrl, Modifier.weight(1.2f)) { modifiers.toggleCtrl() }
            ModKey("ALT", modifiers.alt, Modifier.weight(1.1f)) { modifiers.toggleAlt() }
            ArrowKey(Icons.AutoMirrored.Filled.KeyboardArrowLeft, Modifier.weight(1f)) { session?.let { KeyInput.sendKey(it, KeyEvent.KEYCODE_DPAD_LEFT, modifiers) } }
            ArrowKey(Icons.Filled.KeyboardArrowUp, Modifier.weight(1f)) { session?.let { KeyInput.sendKey(it, KeyEvent.KEYCODE_DPAD_UP, modifiers) } }
            ArrowKey(Icons.Filled.KeyboardArrowDown, Modifier.weight(1f)) { session?.let { KeyInput.sendKey(it, KeyEvent.KEYCODE_DPAD_DOWN, modifiers) } }
            ArrowKey(Icons.AutoMirrored.Filled.KeyboardArrowRight, Modifier.weight(1f)) { session?.let { KeyInput.sendKey(it, KeyEvent.KEYCODE_DPAD_RIGHT, modifiers) } }
            KeyCap("", Modifier.weight(1f), icon = Icons.Outlined.EditNote, accent = if (composerOpen) Brand.Mint else null, highlighted = composerOpen) { onToggleComposer() }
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
                detectTapGestures(onPress = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    currentClick()
                    if (repeat) {
                        coroutineScope {
                            val job = launch {
                                delay(380)
                                while (true) { currentClick(); delay(45) }
                            }
                            tryAwaitRelease()
                            job.cancel()
                        }
                    }
                })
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

