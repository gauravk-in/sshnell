package app.sshnell.terminal

import android.os.Handler
import android.os.Looper
import android.util.Log
import app.sshnell.data.Host
import app.sshnell.data.Repository
import app.sshnell.ssh.HostKeyQuestion
import app.sshnell.ssh.SshConnector
import com.termux.terminal.TerminalEmulator
import com.termux.terminal.TerminalOutput
import com.termux.terminal.TerminalSessionClient
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import net.schmizz.sshj.SSHClient
import net.schmizz.sshj.connection.channel.direct.Session
import java.io.OutputStream
import java.util.concurrent.CompletableFuture
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

enum class SessionStatus { CONNECTING, CONNECTED, DISCONNECTED, FAILED }

data class SessionState(
    val status: SessionStatus = SessionStatus.CONNECTING,
    val title: String = "",
    val message: String? = null,
    val hostKeyQuestion: HostKeyQuestion? = null,
    val currentLine: String = "",
    val lineKnown: Boolean = true,
    val alternateScreen: Boolean = false,
)

/**
 * One interactive SSH shell rendered by a vendored xterm-compatible emulator.
 * All emulator access happens on the main thread; network IO happens on worker threads.
 */
class SshTerminalSession(
    val id: String,
    val host: Host,
    private val repo: Repository,
    private val onClipboardCopy: (String) -> Unit,
) : TerminalOutput(), TerminalSessionClient {

    private val main = Handler(Looper.getMainLooper())
    private val writer = Executors.newSingleThreadExecutor { r -> Thread(r, "sshnell-writer-$id") }
    private val generation = AtomicInteger(0)

    val emulator = TerminalEmulator(this, 80, 24, 3000, this)

    private val _state = MutableStateFlow(SessionState(title = host.label))
    val state: StateFlow<SessionState> = _state.asStateFlow()

    /** Set by the view currently showing this session; invoked on the main thread after output. */
    var onScreenUpdate: (() -> Unit)? = null

    @Volatile private var client: SSHClient? = null
    @Volatile private var sshSession: Session? = null
    @Volatile private var shell: Session.Shell? = null
    @Volatile private var out: OutputStream? = null
    private var pendingHostKey: CompletableFuture<Boolean>? = null

    private val line = StringBuilder()
    private var lineKnown = true

    init {
        emulator.setCursorStyle()
    }

    fun connect(password: String? = null) {
        val gen = generation.incrementAndGet()
        _state.update { it.copy(status = SessionStatus.CONNECTING, message = null) }
        thread(name = "sshnell-session-$id") {
            try {
                val c = SshConnector.connect(repo, host, prompter = { q -> askHostKey(q) }, overridePassword = password)
                if (gen != generation.get()) { runCatching { c.disconnect() }; return@thread }
                val s = c.startSession()
                s.allocatePTY("xterm-256color", emulator.mColumns, emulator.mRows, 0, 0, emptyMap())
                val sh = s.startShell()
                client = c; sshSession = s; shell = sh; out = sh.outputStream
                repo.touchHost(host.id)
                main.post {
                    _state.update { it.copy(status = SessionStatus.CONNECTED, message = null) }
                    // Make sure the server knows the final size (the view may have resized meanwhile).
                    resize(emulator.mColumns, emulator.mRows)
                }
                host.startupCommand?.takeIf { it.isNotBlank() }?.let { sendText(it + "\r") }
                readLoop(sh.inputStream, gen)
            } catch (e: Exception) {
                Log.w(TAG, "Connection failed", e)
                if (gen == generation.get()) {
                    main.post {
                        _state.update { it.copy(status = SessionStatus.FAILED, message = e.message ?: e.javaClass.simpleName, hostKeyQuestion = null) }
                    }
                }
                closeQuietly()
            }
        }
    }

    private fun readLoop(input: java.io.InputStream, gen: Int) {
        val buf = ByteArray(16 * 1024)
        try {
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                if (n == 0) continue
                val chunk = buf.copyOf(n)
                main.post {
                    emulator.append(chunk, chunk.size)
                    val alt = emulator.isAlternateBufferActive
                    if (alt != _state.value.alternateScreen) _state.update { it.copy(alternateScreen = alt) }
                    onScreenUpdate?.invoke()
                }
            }
        } catch (e: Exception) {
            Log.i(TAG, "Read loop ended: ${e.message}")
        }
        if (gen == generation.get()) {
            main.post {
                if (_state.value.status == SessionStatus.CONNECTED)
                    _state.update { it.copy(status = SessionStatus.DISCONNECTED, message = "Connection closed") }
            }
        }
        closeQuietly()
    }

    private fun askHostKey(q: HostKeyQuestion): Boolean {
        val future = CompletableFuture<Boolean>()
        main.post {
            pendingHostKey = future
            _state.update { it.copy(hostKeyQuestion = q) }
        }
        return try {
            future.get(3, TimeUnit.MINUTES)
        } catch (e: Exception) {
            false
        } finally {
            main.post { _state.update { it.copy(hostKeyQuestion = null) } }
        }
    }

    fun answerHostKey(trust: Boolean) {
        pendingHostKey?.complete(trust)
        pendingHostKey = null
        _state.update { it.copy(hostKeyQuestion = null) }
    }

    // ---- Output to server -------------------------------------------------------------------

    override fun write(data: ByteArray, offset: Int, count: Int) {
        val copy = data.copyOfRange(offset, offset + count)
        writer.execute {
            try {
                out?.let { it.write(copy); it.flush() }
            } catch (e: Exception) {
                Log.w(TAG, "Write failed", e)
            }
        }
    }

    /** Sends user input and keeps a best-effort model of the current command line for history/autocomplete. */
    fun sendText(text: String) {
        trackInput(text)
        write(text)
    }

    fun sendCodePoint(codePoint: Int, alt: Boolean) {
        val sb = StringBuilder()
        if (alt) sb.append('\u001b')
        sb.appendCodePoint(codePoint)
        sendText(sb.toString())
    }

    /** Sends an escape sequence (arrows, function keys...) that edits the line in ways we can't model. */
    fun sendKeySequence(seq: String) {
        if (!emulator.isAlternateBufferActive) markLineUnknown()
        write(seq)
    }

    private fun trackInput(text: String) {
        if (emulator.isAlternateBufferActive) return
        var changed = false
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            when {
                ch == '\r' || ch == '\n' -> {
                    val cmd = line.toString()
                    if (lineKnown && cmd.isNotBlank()) repo.recordCommand(cmd, host.id)
                    line.clear(); lineKnown = true; changed = true
                }
                ch == '\u007f' || ch == '\b' -> { if (line.isNotEmpty()) line.setLength(line.length - 1); changed = true }
                ch == '\u0003' || ch == '\u0015' -> { line.clear(); lineKnown = true; changed = true } // ^C, ^U
                ch == '\u0017' -> { // ^W delete word
                    val trimmed = line.trimEnd()
                    val cut = trimmed.lastIndexOf(' ') + 1
                    line.setLength(cut); changed = true
                }
                ch == '\t' || ch == '\u001b' || ch.code < 32 -> { lineKnown = false; changed = true; if (ch == '\u001b') i = text.length }
                else -> { line.append(ch); changed = true }
            }
            i++
        }
        if (changed) _state.update { it.copy(currentLine = line.toString(), lineKnown = lineKnown) }
    }

    private fun markLineUnknown() {
        lineKnown = false
        _state.update { it.copy(lineKnown = false) }
    }

    /** Replaces the current shell line with [command] (Ctrl-U then the text), optionally executing it. */
    fun replaceLine(command: String, execute: Boolean) {
        val current = line.toString()
        if (lineKnown && command.startsWith(current)) {
            sendText(command.substring(current.length) + if (execute) "\r" else "")
        } else {
            sendText("\u0015" + command + if (execute) "\r" else "")
        }
    }

    /** Runs a full command from the composer, recording it in history. */
    fun runCommand(command: String) {
        replaceLine(command, execute = true)
    }

    fun resize(columns: Int, rows: Int) {
        if (columns <= 0 || rows <= 0) return
        if (columns != emulator.mColumns || rows != emulator.mRows) emulator.resize(columns, rows)
        val sh = shell ?: return
        writer.execute { runCatching { sh.changeWindowDimensions(columns, rows, 0, 0) } }
    }

    fun disconnect() {
        generation.incrementAndGet()
        pendingHostKey?.complete(false)
        _state.update { it.copy(status = SessionStatus.DISCONNECTED, message = "Disconnected") }
        closeQuietly()
    }

    fun destroy() {
        disconnect()
        writer.shutdown()
    }

    private fun closeQuietly() {
        val sh = shell; val s = sshSession; val c = client
        shell = null; sshSession = null; client = null; out = null
        thread(name = "sshnell-close") {
            runCatching { sh?.close() }
            runCatching { s?.close() }
            runCatching { c?.disconnect() }
        }
    }

    val isConnected: Boolean get() = _state.value.status == SessionStatus.CONNECTED

    // ---- TerminalOutput callbacks (main thread) ---------------------------------------------

    override fun titleChanged(oldTitle: String?, newTitle: String?) {
        _state.update { it.copy(title = newTitle?.takeIf { t -> t.isNotBlank() } ?: host.label) }
    }

    override fun onCopyTextToClipboard(text: String?) { text?.let(onClipboardCopy) }
    override fun onPasteTextFromClipboard() {}
    override fun onBell() {}
    override fun onColorsChanged() { onScreenUpdate?.invoke() }

    // ---- TerminalSessionClient --------------------------------------------------------------

    override fun onTerminalCursorStateChange(state: Boolean) { onScreenUpdate?.invoke() }
    override fun getTerminalCursorStyle(): Int = TerminalEmulator.TERMINAL_CURSOR_STYLE_BAR
    override fun logError(tag: String?, message: String?) { Log.e(tag ?: TAG, message ?: "") }
    override fun logWarn(tag: String?, message: String?) { Log.w(tag ?: TAG, message ?: "") }
    override fun logInfo(tag: String?, message: String?) {}
    override fun logDebug(tag: String?, message: String?) {}
    override fun logVerbose(tag: String?, message: String?) {}
    override fun logStackTraceWithMessage(tag: String?, message: String?, e: Exception?) { Log.e(tag ?: TAG, message, e) }
    override fun logStackTrace(tag: String?, e: Exception?) { Log.e(tag ?: TAG, "error", e) }

    companion object { private const val TAG = "SSHnellSession" }
}
