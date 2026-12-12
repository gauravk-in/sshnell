package app.sshnell.terminal

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import app.sshnell.billing.Pro
import app.sshnell.data.Host
import app.sshnell.data.Repository
import app.sshnell.service.SessionService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.UUID

/** Holds every open terminal tab for the lifetime of the process (kept alive by [SessionService]). */
object SessionManager {

    private val _sessions = MutableStateFlow<List<SshTerminalSession>>(emptyList())
    val sessions: StateFlow<List<SshTerminalSession>> = _sessions.asStateFlow()

    private val _activeId = MutableStateFlow<String?>(null)
    val activeId: StateFlow<String?> = _activeId.asStateFlow()

    private lateinit var appContext: Context
    private val main = Handler(Looper.getMainLooper())

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    /** False when the free tier's session limit is reached (see [Pro.sessionLimit]). */
    fun canOpenAnother(): Boolean = Pro.sessionLimit?.let { _sessions.value.size < it } ?: true

    /** True if [openOrFocus] would re-use a live tab for [host] instead of opening a new one. */
    fun hasLiveSession(host: Host): Boolean = _sessions.value.any { it.host.id == host.id && it.isConnected }

    /** Opens a new tab for [host] (multiple tabs per host are allowed) and makes it active. */
    fun open(host: Host): SshTerminalSession {
        val repo = Repository.get(appContext)
        val session = SshTerminalSession(UUID.randomUUID().toString(), host, repo) { text ->
            main.post {
                val cm = appContext.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("SSHnell", text))
            }
        }
        _sessions.update { it + session }
        _activeId.value = session.id
        session.connect()
        SessionService.sync(appContext)
        return session
    }

    /** Re-uses a live tab for [host] if one exists, otherwise opens a new one. */
    fun openOrFocus(host: Host): SshTerminalSession {
        val existing = _sessions.value.firstOrNull { it.host.id == host.id && it.isConnected }
        if (existing != null) { _activeId.value = existing.id; return existing }
        return open(host)
    }

    fun get(id: String?): SshTerminalSession? = _sessions.value.firstOrNull { it.id == id }

    fun setActive(id: String) { _activeId.value = id }

    fun close(id: String) {
        val s = get(id) ?: return
        s.destroy()
        val remaining = _sessions.value.filterNot { it.id == id }
        _sessions.value = remaining
        if (_activeId.value == id) _activeId.value = remaining.lastOrNull()?.id
        SessionService.sync(appContext)
    }

    fun closeAll() {
        _sessions.value.forEach { it.destroy() }
        _sessions.value = emptyList()
        _activeId.value = null
        SessionService.sync(appContext)
    }

    fun cycle(delta: Int) {
        val list = _sessions.value
        if (list.size < 2) return
        val idx = list.indexOfFirst { it.id == _activeId.value }.coerceAtLeast(0)
        _activeId.value = list[(idx + delta + list.size) % list.size].id
    }
}
