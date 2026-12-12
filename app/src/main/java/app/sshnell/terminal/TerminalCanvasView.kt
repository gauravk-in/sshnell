package app.sshnell.terminal

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Typeface
import android.text.InputType
import android.util.TypedValue
import android.view.GestureDetector
import android.view.KeyCharacterMap
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodManager
import com.termux.terminal.KeyHandler
import com.termux.terminal.TerminalEmulator
import com.termux.terminal.TextStyle
import com.termux.view.TerminalRenderer
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Callbacks for gestures the terminal view recognises. */
interface TerminalGestureListener {
    fun onDoubleTap()
    fun onTwoFingerTap()
    fun onTwoFingerSwipe(direction: Int)
    fun onLongPress()
    fun onFontSizeChanged(sp: Int)
}

/**
 * Draws an [SshTerminalSession] with the vendored Termux renderer and turns touch, IME and
 * hardware keyboard input into terminal input.
 *
 * Gestures: tap = keyboard, double tap = Tab, long press = menu, vertical drag = scrollback
 * (or arrow keys in full-screen apps like vim/htop), horizontal drag = move cursor,
 * pinch = font size, two-finger tap = Esc, two-finger swipe left/right = switch tab,
 * two-finger swipe up/down = Up/Down arrow keys.
 */
@SuppressLint("ViewConstructor")
class TerminalCanvasView(context: Context, private val modifiers: Modifiers) : View(context) {

    var session: SshTerminalSession? = null
        private set
    var gestureListener: TerminalGestureListener? = null

    /** Called on every touch-down, so split-screen panes can take focus. */
    var onTouched: (() -> Unit)? = null

    private val updateCallback: () -> Unit = { onScreenUpdated() }

    private var fontSizeSp = 13
    private var renderer = makeRenderer(fontSizeSp)
    private var topRow = 0

    private var scrollRemainderY = 0f
    private var scrollRemainderX = 0f
    private var scrollAxis = 0 // 0 undecided, 1 vertical, 2 horizontal
    private var scaling = false
    private var scaleAccum = 1f

    private var twoFingerStartX = 0f
    private var twoFingerStartY = 0f
    private var twoFingerStartTime = 0L
    private var twoFingerActive = false
    private var twoFingerMoved = false
    private var twoFingerAxis = 0 // 0 undecided, 1 vertical (arrows), 2 horizontal (tabs)
    private var twoFingerLastY = 0f
    private var twoFingerArrowAccum = 0f

    init {
        isFocusable = true
        isFocusableInTouchMode = true
    }

    fun attach(s: SshTerminalSession) {
        if (session === s && s.onScreenUpdate === updateCallback) return
        session?.let { if (it.onScreenUpdate === updateCallback) it.onScreenUpdate = null }
        session = s
        topRow = 0
        s.onScreenUpdate = updateCallback
        updateSize()
        invalidate()
    }

    fun detach() {
        session?.let { if (it.onScreenUpdate === updateCallback) it.onScreenUpdate = null }
        session = null
        invalidate()
    }

    fun setFontSize(sp: Int) {
        val clamped = sp.coerceIn(MIN_FONT, MAX_FONT)
        if (clamped == fontSizeSp) return
        fontSizeSp = clamped
        renderer = makeRenderer(clamped)
        updateSize()
        invalidate()
    }

    private fun makeRenderer(sp: Int): TerminalRenderer {
        val px = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp.toFloat(), resources.displayMetrics).roundToInt()
        return TerminalRenderer(px, Typeface.MONOSPACE)
    }

    private fun onScreenUpdated() {
        val emu = session?.emulator ?: return
        if (topRow < 0) {
            val activeTranscript = emu.screen.activeTranscriptRows
            topRow = max(-activeTranscript, topRow - emu.scrollCounter)
        }
        emu.clearScrollCounter()
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        updateSize()
    }

    private fun updateSize() {
        val s = session ?: return
        if (width == 0 || height == 0) return
        val cols = max(4, ((width - paddingLeft - paddingRight) / renderer.fontWidth).toInt())
        val rows = max(4, (height - renderer.fontLineSpacingAndAscent) / renderer.fontLineSpacing)
        s.resize(cols, rows)
        topRow = 0
    }

    override fun onDraw(canvas: Canvas) {
        // drawColor() fills the whole clip, which inside Compose can extend beyond this view and
        // paint over neighbouring UI (it hid the tab bar). Clip to our own bounds first.
        canvas.clipRect(0, 0, width, height)
        val emu = session?.emulator
        if (emu == null) {
            canvas.drawColor(TerminalTheme.background)
            return
        }
        canvas.drawColor(emu.mColors.mCurrentColors[TextStyle.COLOR_INDEX_BACKGROUND])
        renderer.render(emu, canvas, topRow, -1, -1, -1, -1)
    }

    // ---- Keyboard ---------------------------------------------------------------------------

    fun showKeyboard() {
        requestFocus()
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.showSoftInput(this, InputMethodManager.SHOW_IMPLICIT)
    }

    fun hideKeyboard() {
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(windowToken, 0)
    }

    override fun onCheckIsTextEditor(): Boolean = true

    override fun onCreateInputConnection(outAttrs: EditorInfo): InputConnection {
        // Visible-password + no-suggestions keeps IMEs from composing/autocorrecting shell input.
        outAttrs.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD or
            InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        outAttrs.imeOptions = EditorInfo.IME_FLAG_NO_FULLSCREEN or EditorInfo.IME_FLAG_NO_EXTRACT_UI
        return object : BaseInputConnection(this, true) {
            override fun commitText(text: CharSequence?, newCursorPosition: Int): Boolean {
                super.commitText(text, newCursorPosition)
                sendEditable()
                return true
            }

            override fun finishComposingText(): Boolean {
                super.finishComposingText()
                sendEditable()
                return true
            }

            override fun deleteSurroundingText(beforeLength: Int, afterLength: Int): Boolean {
                val del = KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DEL)
                repeat(max(1, beforeLength)) { sendKeyEvent(del) }
                return super.deleteSurroundingText(beforeLength, afterLength)
            }

            private fun sendEditable() {
                val e = editable ?: return
                val text = e.toString()
                e.clear()
                typeText(text)
            }
        }
    }

    /** Types IME text into the session, converting newline to CR and honouring sticky modifiers. */
    fun typeText(text: String) {
        val s = session ?: return
        topRow = 0
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            i += Character.charCount(cp)
            if (cp in 1..31 && cp != 27 && cp != '\n'.code && cp != '\t'.code) {
                // Some keyboards send raw control characters for Ctrl+key.
                KeyInput.typeCodePoint(s, cp + 96, modifiers, ctrlFromEvent = true)
            } else {
                KeyInput.typeCodePoint(s, cp, modifiers)
            }
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val s = session ?: return super.onKeyDown(keyCode, event)
        if (event.isSystem && keyCode != KeyEvent.KEYCODE_ENTER) return super.onKeyDown(keyCode, event)
        if (event.action == KeyEvent.ACTION_MULTIPLE && keyCode == KeyEvent.KEYCODE_UNKNOWN) {
            event.characters?.let { typeText(it) }
            return true
        }
        topRow = 0
        val stickyCtrl = modifiers.ctrl != ModState.OFF
        val stickyAlt = modifiers.alt != ModState.OFF
        var keyMod = 0
        if (event.isCtrlPressed) keyMod = keyMod or KeyHandler.KEYMOD_CTRL
        if (event.isAltPressed) keyMod = keyMod or KeyHandler.KEYMOD_ALT
        if (event.isShiftPressed) keyMod = keyMod or KeyHandler.KEYMOD_SHIFT
        val special = KeyHandler.getCode(
            keyCode, keyMod or (if (stickyCtrl) KeyHandler.KEYMOD_CTRL else 0) or
                (if (stickyAlt) KeyHandler.KEYMOD_ALT else 0),
            s.emulator.isCursorKeysApplicationMode, s.emulator.isKeypadApplicationMode
        )
        if (special != null) {
            modifiers.consume()
            if (keyCode == KeyEvent.KEYCODE_ENTER || keyCode == KeyEvent.KEYCODE_DEL || keyCode == KeyEvent.KEYCODE_TAB) s.sendText(special)
            else s.sendKeySequence(special)
            return true
        }
        val meta = event.metaState and (KeyEvent.META_CTRL_MASK or KeyEvent.META_ALT_ON or KeyEvent.META_ALT_LEFT_ON).inv()
        val uc = event.getUnicodeChar(meta)
        if (uc == 0 || (uc and KeyCharacterMap.COMBINING_ACCENT) != 0) return super.onKeyDown(keyCode, event)
        KeyInput.typeCodePoint(s, uc, modifiers, ctrlFromEvent = event.isCtrlPressed, altFromEvent = event.isAltPressed)
        return true
    }

    // ---- Touch ------------------------------------------------------------------------------

    private val gestureDetector = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent): Boolean {
            scrollAxis = 0; scrollRemainderX = 0f; scrollRemainderY = 0f
            return true
        }

        override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
            val emu = session?.emulator
            if (emu != null && emu.isMouseTrackingActive) {
                val col = (e.x / renderer.fontWidth).toInt() + 1
                val row = ((e.y - renderer.fontLineSpacingAndAscent) / renderer.fontLineSpacing).toInt() + 1
                emu.sendMouseEvent(TerminalEmulator.MOUSE_LEFT_BUTTON, col, row, true)
                emu.sendMouseEvent(TerminalEmulator.MOUSE_LEFT_BUTTON, col, row, false)
            }
            showKeyboard()
            return true
        }

        override fun onDoubleTap(e: MotionEvent): Boolean {
            gestureListener?.onDoubleTap()
            return true
        }

        override fun onLongPress(e: MotionEvent) {
            if (!scaling && !twoFingerActive) {
                performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
                gestureListener?.onLongPress()
            }
        }

        override fun onScroll(e1: MotionEvent?, e2: MotionEvent, dx: Float, dy: Float): Boolean {
            if (scaling || twoFingerActive || e2.pointerCount > 1) return true
            if (scrollAxis == 0) scrollAxis = if (abs(dy) >= abs(dx)) 1 else 2
            if (scrollAxis == 1) scrollVertical(dy) else scrollHorizontal(dx)
            return true
        }
    })

    private val scaleDetector = ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScaleBegin(detector: ScaleGestureDetector): Boolean {
            scaleAccum = 1f
            return true
        }

        override fun onScale(detector: ScaleGestureDetector): Boolean {
            scaleAccum *= detector.scaleFactor
            if (abs(scaleAccum - 1f) > 0.12f) {
                scaling = true
                val next = if (scaleAccum > 1f) fontSizeSp + 1 else fontSizeSp - 1
                scaleAccum = 1f
                setFontSize(next)
                gestureListener?.onFontSizeChanged(fontSizeSp)
            }
            return true
        }
    })

    private fun scrollVertical(dy: Float) {
        val emu = session?.emulator ?: return
        scrollRemainderY += dy
        val lines = (scrollRemainderY / renderer.fontLineSpacing).toInt()
        if (lines == 0) return
        scrollRemainderY -= lines * renderer.fontLineSpacing
        if (emu.isAlternateBufferActive) {
            // Full-screen apps (vim, less, htop): translate drags into wheel or arrow keys.
            val s = session ?: return
            repeat(abs(lines)) {
                if (emu.isMouseTrackingActive) {
                    emu.sendMouseEvent(if (lines > 0) TerminalEmulator.MOUSE_WHEELDOWN_BUTTON else TerminalEmulator.MOUSE_WHEELUP_BUTTON, 1, 1, true)
                } else {
                    KeyInput.sendKey(s, if (lines > 0) KeyEvent.KEYCODE_DPAD_DOWN else KeyEvent.KEYCODE_DPAD_UP, null)
                }
            }
        } else {
            val minTop = -emu.screen.activeTranscriptRows
            topRow = min(0, max(minTop, topRow + lines))
            invalidate()
        }
    }

    private fun scrollHorizontal(dx: Float) {
        val s = session ?: return
        scrollRemainderX += dx
        val step = renderer.fontWidth * 1.6f
        val cells = (scrollRemainderX / step).toInt()
        if (cells == 0) return
        scrollRemainderX -= cells * step
        repeat(abs(cells)) {
            KeyInput.sendKey(s, if (cells > 0) KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT, null)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        scaleDetector.onTouchEvent(event)
        if (event.actionMasked == MotionEvent.ACTION_DOWN) onTouched?.invoke()
        when (event.actionMasked) {
            MotionEvent.ACTION_POINTER_DOWN -> if (event.pointerCount == 2) {
                twoFingerActive = true
                twoFingerMoved = false
                twoFingerStartX = (event.getX(0) + event.getX(1)) / 2
                twoFingerStartY = (event.getY(0) + event.getY(1)) / 2
                twoFingerStartTime = event.eventTime
                twoFingerAxis = 0
                twoFingerLastY = twoFingerStartY
                twoFingerArrowAccum = 0f
            }
            MotionEvent.ACTION_MOVE -> if (twoFingerActive && event.pointerCount >= 2) {
                val cx = (event.getX(0) + event.getX(1)) / 2
                val cy = (event.getY(0) + event.getY(1)) / 2
                if (abs(cx - twoFingerStartX) > touchSlop() || abs(cy - twoFingerStartY) > touchSlop()) {
                    twoFingerMoved = true
                    if (twoFingerAxis == 0 && !scaling) {
                        twoFingerAxis = if (abs(cy - twoFingerStartY) > abs(cx - twoFingerStartX)) 1 else 2
                        twoFingerLastY = cy
                    }
                }
                if (twoFingerAxis == 1 && !scaling) {
                    // Two-finger swipe up/down = Up/Down arrow (shell history, menus), repeating as you drag.
                    twoFingerArrowAccum += cy - twoFingerLastY
                    twoFingerLastY = cy
                    val step = renderer.fontLineSpacing * 2f
                    val s = session
                    while (abs(twoFingerArrowAccum) >= step && s != null) {
                        val up = twoFingerArrowAccum < 0
                        KeyInput.sendKey(s, if (up) KeyEvent.KEYCODE_DPAD_UP else KeyEvent.KEYCODE_DPAD_DOWN, null)
                        twoFingerArrowAccum += if (up) step else -step
                        performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                    }
                }
            }
            MotionEvent.ACTION_POINTER_UP -> if (twoFingerActive && event.pointerCount == 2) {
                val cx = (event.getX(0) + event.getX(1)) / 2
                val dx = cx - twoFingerStartX
                val elapsed = event.eventTime - twoFingerStartTime
                when {
                    scaling -> {}
                    !twoFingerMoved && elapsed < 350 -> gestureListener?.onTwoFingerTap()
                    twoFingerAxis == 2 && abs(dx) > width / 5f -> gestureListener?.onTwoFingerSwipe(if (dx < 0) 1 else -1)
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                gestureDetector.onTouchEvent(event)
                twoFingerActive = false
                scaling = false
                return true
            }
        }
        if (!twoFingerActive) gestureDetector.onTouchEvent(event)
        return true
    }

    private fun touchSlop(): Float = 24 * resources.displayMetrics.density

    /** Text currently visible on screen (used for "copy screen"). */
    fun visibleText(): String {
        val emu = session?.emulator ?: return ""
        return emu.screen.getSelectedText(0, topRow, emu.mColumns, topRow + emu.mRows - 1).trimEnd()
    }

    fun transcriptText(): String = session?.emulator?.screen?.transcriptText?.trimEnd() ?: ""

    companion object {
        const val MIN_FONT = 7
        const val MAX_FONT = 28
    }
}
