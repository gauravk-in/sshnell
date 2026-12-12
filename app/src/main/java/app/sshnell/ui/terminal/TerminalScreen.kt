package app.sshnell.ui.terminal

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.VerticalSplit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.sshnell.data.Host
import app.sshnell.data.Repository
import app.sshnell.terminal.Autocomplete
import app.sshnell.terminal.KeyInput
import app.sshnell.terminal.Modifiers
import app.sshnell.terminal.SessionManager
import app.sshnell.terminal.SessionState
import app.sshnell.terminal.SessionStatus
import app.sshnell.terminal.SshTerminalSession
import app.sshnell.terminal.TerminalCanvasView
import app.sshnell.terminal.TerminalGestureListener
import app.sshnell.terminal.TerminalTheme
import app.sshnell.ui.LetterAvatar
import app.sshnell.ui.theme.Brand
import app.sshnell.ui.theme.LocalPalette
import app.sshnell.ui.theme.MonoFamily

/** Screens at least this wide (foldables unfolded, tablets, landscape) can split into two panes. */
private const val SPLIT_MIN_WIDTH_DP = 600

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TerminalScreen(onBack: () -> Unit, onNewConnection: () -> Unit, onOpenSettings: () -> Unit) {
    val context = LocalContext.current
    val repo = remember { Repository.get(context) }
    val data by repo.data.collectAsStateWithLifecycle()
    val settings = data.settings
    val sessions by SessionManager.sessions.collectAsStateWithLifecycle()
    val activeId by SessionManager.activeId.collectAsStateWithLifecycle()

    val wide = LocalConfiguration.current.screenWidthDp >= SPLIT_MIN_WIDTH_DP
    var splitOn by rememberSaveable { mutableStateOf(false) }
    val split = splitOn && wide
    var leftId by rememberSaveable { mutableStateOf<String?>(null) }
    var rightId by rememberSaveable { mutableStateOf<String?>(null) }
    var focusedPane by rememberSaveable { mutableIntStateOf(0) }

    val active = sessions.firstOrNull { it.id == activeId } ?: sessions.firstOrNull()
    val left = if (split) sessions.firstOrNull { it.id == leftId } ?: active else active
    val right = if (split) sessions.firstOrNull { it.id == rightId && it.id != left?.id } else null
    val session: SshTerminalSession? = if (split && focusedPane == 1) right ?: left else left
    val placeholder = remember { kotlinx.coroutines.flow.MutableStateFlow(SessionState()) }
    val state by (session?.state ?: placeholder).collectAsState()

    val modifiers = remember { Modifiers() }
    val views = remember { arrayOfNulls<TerminalCanvasView>(2) }
    var composerOpen by rememberSaveable { mutableStateOf(settings.composerByDefault) }
    var composer by remember { mutableStateOf(TextFieldValue("")) }
    var showActions by remember { mutableStateOf(false) }
    var showHelp by remember { mutableStateOf(false) }
    var selectText by remember { mutableStateOf<String?>(null) }
    var menu by remember { mutableStateOf(false) }
    val composerFocus = remember { FocusRequester() }

    LaunchedEffect(sessions.isEmpty()) { if (sessions.isEmpty()) onBack() }

    fun focusPane(index: Int) {
        focusedPane = index
        val s = if (index == 0) left else right
        s?.let { SessionManager.setActive(it.id) }
    }

    fun selectTab(id: String) {
        if (!split) { SessionManager.setActive(id); return }
        val l = left?.id; val r = right?.id
        when {
            id == l -> focusPane(0)
            id == r -> focusPane(1)
            focusedPane == 1 -> { rightId = id; leftId = l; SessionManager.setActive(id) }
            else -> { leftId = id; rightId = r; SessionManager.setActive(id) }
        }
    }

    fun toggleSplit() {
        if (splitOn) { splitOn = false; focusedPane = 0; return }
        leftId = active?.id
        rightId = sessions.firstOrNull { it.id != active?.id }?.id
        focusedPane = 0
        splitOn = true
    }

    val focusedView: () -> TerminalCanvasView? = { views[if (split) focusedPane else 0] }

    val gestures = object : TerminalGestureListener {
        override fun onDoubleTap() { session?.let { KeyInput.sendKey(it, KeyEvent.KEYCODE_TAB, modifiers) } }
        override fun onTwoFingerTap() { session?.let { KeyInput.sendKey(it, KeyEvent.KEYCODE_ESCAPE, null) } }
        override fun onTwoFingerSwipe(direction: Int) {
            if (split) focusPane(if (focusedPane == 0) 1 else 0) else SessionManager.cycle(direction)
        }
        override fun onLongPress() { showActions = true }
        override fun onFontSizeChanged(sp: Int) { repo.updateSettings { it.copy(fontSizeSp = sp) } }
    }

    BackHandler { onBack() }

    val suggestionInput: String? = when {
        state.alternateScreen -> null
        composerOpen -> composer.text
        state.lineKnown -> state.currentLine
        else -> ""
    }
    val suggestions = remember(suggestionInput, data.history, data.snippets, session?.host?.id) {
        suggestionInput?.takeIf { it.isNotEmpty() }?.let { Autocomplete.suggest(it, session?.host?.id, data.history, data.snippets) } ?: emptyList()
    }

    fun sendComposer() {
        val s = session ?: return
        val text = composer.text
        if (text.isBlank()) { s.sendText("\r"); return }
        s.runCommand(text)
        composer = TextFieldValue("")
    }

    // Provide light content colour: without a Surface, Text/Icon default to black on this dark screen.
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
    Column(
        Modifier
            .fillMaxSize()
            .background(Color(android.graphics.Color.parseColor(LocalPalette.current.terminal.background)))
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        // ---- Tab strip ----------------------------------------------------------------------
        Row(
            Modifier.fillMaxWidth().background(Brand.Surface).padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Hosts") }
            LazyRow(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items(sessions, key = { it.id }) { s ->
                    val pane = when {
                        !split -> null
                        s.id == left?.id -> "L"
                        s.id == right?.id -> "R"
                        else -> null
                    }
                    SessionTab(
                        s,
                        selected = s.id == session?.id,
                        visible = s.id == left?.id || s.id == right?.id,
                        paneBadge = pane,
                        onClick = { selectTab(s.id) },
                        onClose = { SessionManager.close(s.id) },
                    )
                }
            }
            if (wide) {
                IconButton(onClick = { toggleSplit() }) {
                    Icon(Icons.Outlined.VerticalSplit, if (split) "Single pane" else "Split screen", tint = if (split) Brand.Mint else Brand.Muted)
                }
            }
            IconButton(onClick = onNewConnection) { Icon(Icons.Filled.Add, "New connection", tint = Brand.Mint) }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "More") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Paste") }, onClick = { menu = false; paste(context, session) })
                    DropdownMenuItem(text = { Text("Select text…") }, onClick = { menu = false; selectText = focusedView()?.transcriptText() })
                    if (wide) DropdownMenuItem(text = { Text(if (split) "Single pane" else "Split screen") }, onClick = { menu = false; toggleSplit() })
                    DropdownMenuItem(
                        text = { Text(if (settings.showKeysBar) "Hide shortcut keys" else "Show shortcut keys") },
                        onClick = { menu = false; repo.updateSettings { it.copy(showKeysBar = !it.showKeysBar) } },
                    )
                    DropdownMenuItem(
                        text = { Text(if (settings.showCommandBar) "Hide command bar" else "Show command bar") },
                        onClick = { menu = false; repo.updateSettings { it.copy(showCommandBar = !it.showCommandBar) } },
                    )
                    DropdownMenuItem(text = { Text("Bigger text") }, onClick = { menu = false; changeFont(repo, +1, settings.fontSizeSp) })
                    DropdownMenuItem(text = { Text("Smaller text") }, onClick = { menu = false; changeFont(repo, -1, settings.fontSizeSp) })
                    DropdownMenuItem(text = { Text("Gestures & keys") }, onClick = { menu = false; showHelp = true })
                    DropdownMenuItem(text = { Text("Settings") }, onClick = { menu = false; onOpenSettings() })
                    HorizontalDivider()
                    if (session?.isConnected == true) {
                        DropdownMenuItem(text = { Text("Disconnect") }, onClick = { menu = false; session.disconnect() })
                    } else if (session != null) {
                        DropdownMenuItem(text = { Text("Reconnect") }, onClick = { menu = false; session.connect() })
                    }
                    DropdownMenuItem(text = { Text("Close tab", color = Brand.Coral) }, onClick = { menu = false; session?.let { SessionManager.close(it.id) } })
                }
            }
        }

        // ---- Terminal pane(s) ---------------------------------------------------------------
        Row(Modifier.weight(1f).fillMaxWidth()) {
            TerminalPane(
                session = left,
                modifiers = modifiers,
                fontSizeSp = settings.fontSizeSp,
                keepScreenOn = settings.keepScreenOn,
                gestures = gestures,
                focused = split && focusedPane == 0,
                onTouched = { if (split && focusedPane != 0) focusPane(0) },
                onView = { views[0] = it },
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
            if (split) {
                Box(Modifier.width(1.dp).fillMaxHeight().background(Brand.Outline))
                if (right != null) {
                    TerminalPane(
                        session = right,
                        modifiers = modifiers,
                        fontSizeSp = settings.fontSizeSp,
                        keepScreenOn = settings.keepScreenOn,
                        gestures = gestures,
                        focused = focusedPane == 1,
                        onTouched = { if (focusedPane != 1) focusPane(1) },
                        onView = { views[1] = it },
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                } else {
                    PanePicker(
                        hosts = data.hosts,
                        openSessions = sessions.filter { it.id != left?.id },
                        onPickSession = { s -> rightId = s.id; focusPane(1) },
                        onPickHost = { h ->
                            if (!SessionManager.canOpenAnother()) { app.sshnell.ui.Paywall.show(null, null); return@PanePicker }
                            val s = SessionManager.open(h)
                            leftId = left?.id
                            rightId = s.id
                            focusedPane = 1
                        },
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                }
            }
        }

        // ---- Command bar --------------------------------------------------------------------
        if (settings.showCommandBar && suggestionInput != null) {
            CommandBar(
                input = suggestionInput,
                suggestions = suggestions,
                pinned = settings.pinnedCommands,
                onInsert = { text ->
                    if (composerOpen) composer = TextFieldValue(text, TextRange(text.length))
                    else session?.replaceLine(text, execute = false)
                },
                onRun = { text ->
                    session?.runCommand(text)
                    composer = TextFieldValue("")
                },
                onPin = { repo.pinCommand(it) },
                onUnpin = { repo.unpinCommand(it) },
            )
        }

        // ---- Composer -----------------------------------------------------------------------
        if (composerOpen) {
            Row(
                Modifier.fillMaxWidth().background(Brand.Surface).padding(start = 8.dp, end = 4.dp, top = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextField(
                    value = composer,
                    onValueChange = { composer = it },
                    placeholder = { Text("Type a command, pick a suggestion, hit send", fontSize = 13.sp) },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFamily),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false, imeAction = ImeAction.Send,
                    ),
                    keyboardActions = KeyboardActions(onSend = { sendComposer() }),
                    shape = RoundedCornerShape(14.dp),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Brand.SurfaceHighest, unfocusedContainerColor = Brand.SurfaceHighest,
                        focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                    ),
                    modifier = Modifier.weight(1f).focusRequester(composerFocus),
                )
                IconButton(onClick = { sendComposer() }) { Icon(Icons.AutoMirrored.Filled.Send, "Send", tint = Brand.Mint) }
            }
            LaunchedEffect(Unit) { runCatching { composerFocus.requestFocus() } }
        }

        if (settings.showKeysBar) {
            ExtraKeysBar(
                session = session,
                modifiers = modifiers,
                composerOpen = composerOpen,
                onToggleComposer = {
                    composerOpen = !composerOpen
                    if (!composerOpen) focusedView()?.showKeyboard()
                },
            )
        }
    }

    }

    // ---- Host key prompts (any tab) -----------------------------------------------------------
    sessions.forEach { s ->
        key(s.id) {
            val st by s.state.collectAsState()
            st.hostKeyQuestion?.let { q ->
                AlertDialog(
                    onDismissRequest = {},
                    title = { Text(if (q.previousFingerprint != null) "Host key changed!" else "Trust ${s.host.label}?") },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (q.previousFingerprint != null) {
                                Text(
                                    "The key for ${q.hostPort} is different from the one saved earlier. This can mean the server was reinstalled, or that someone is intercepting the connection.",
                                    color = Brand.Coral,
                                )
                                Text("Saved: ${q.previousFingerprint}", fontFamily = MonoFamily, fontSize = 11.sp, color = Brand.Muted)
                            } else {
                                Text("First connection to ${q.hostPort}. Check that the fingerprint matches the server before trusting it.")
                            }
                            Text(q.keyType, fontFamily = MonoFamily, fontSize = 12.sp, color = Brand.Muted)
                            Text(q.fingerprint, fontFamily = MonoFamily, fontSize = 12.sp)
                        }
                    },
                    confirmButton = { TextButton(onClick = { s.answerHostKey(true) }) { Text(if (q.previousFingerprint != null) "Trust new key" else "Trust") } },
                    dismissButton = { TextButton(onClick = { s.answerHostKey(false) }) { Text("Cancel") } },
                )
            }
        }
    }

    if (showActions) {
        ModalBottomSheet(onDismissRequest = { showActions = false }, containerColor = Brand.Surface) {
            Column(Modifier.padding(bottom = 24.dp)) {
                SheetAction("Paste") { showActions = false; paste(context, session) }
                SheetAction("Select & copy text") { showActions = false; selectText = focusedView()?.transcriptText() }
                SheetAction("Copy visible screen") { showActions = false; copyToClipboard(context, focusedView()?.visibleText() ?: "") }
                SheetAction(if (composerOpen) "Hide command composer" else "Open command composer") { showActions = false; composerOpen = !composerOpen }
                if (wide) SheetAction(if (split) "Single pane" else "Split screen") { showActions = false; toggleSplit() }
                SheetAction("Gestures & keys") { showActions = false; showHelp = true }
            }
        }
    }

    selectText?.let { text ->
        ModalBottomSheet(onDismissRequest = { selectText = null }, containerColor = Brand.Ink) {
            Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
                Text("Long-press to select, then copy", color = Brand.Muted, style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.size(8.dp))
                SelectionContainer {
                    Text(
                        text.takeLast(20_000),
                        fontFamily = MonoFamily, fontSize = 11.sp,
                        modifier = Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState(Int.MAX_VALUE)),
                    )
                }
                TextButton(onClick = { copyToClipboard(context, text); selectText = null }) { Text("Copy everything") }
            }
        }
    }

    if (showHelp) {
        ModalBottomSheet(onDismissRequest = { showHelp = false }, containerColor = Brand.Surface) {
            Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Gestures & keys", style = MaterialTheme.typography.titleLarge)
                listOf(
                    "Tap" to "Show keyboard",
                    "Double tap" to "Tab (shell completion)",
                    "Two-finger tap" to "Esc (great for vim)",
                    "Two-finger swipe ↑/↓" to "Up/Down arrow (shell history), repeats as you drag",
                    "Two-finger swipe ←/→" to "Next/previous tab (split screen: other pane)",
                    "Drag up/down" to "Scroll back; arrow keys in vim, less, htop",
                    "Drag left/right" to "Move the cursor like a trackpad",
                    "Pinch" to "Text size",
                    "Long press" to "Paste, copy, select text",
                    "CTRL / ALT" to "Tap: next key only. Tap twice: lock. Third tap: off",
                    "Hold an arrow" to "Auto-repeat",
                    "Command bar" to "Tap to insert, long-press to run, pin or remove. + adds a command",
                    "✎ key" to "Command composer for long commands",
                    "Split icon" to "Two sessions side by side (wide screens and unfolded foldables)",
                ).forEach { (g, d) ->
                    Row {
                        Text(g, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(150.dp))
                        Text(d, color = Brand.Muted)
                    }
                }
            }
        }
    }
}

@Composable
private fun TerminalPane(
    session: SshTerminalSession?,
    modifiers: Modifiers,
    fontSizeSp: Int,
    keepScreenOn: Boolean,
    gestures: TerminalGestureListener,
    focused: Boolean,
    onTouched: () -> Unit,
    onView: (TerminalCanvasView?) -> Unit,
    modifier: Modifier,
) {
    val placeholder = remember { kotlinx.coroutines.flow.MutableStateFlow(SessionState()) }
    val state by (session?.state ?: placeholder).collectAsState()
    Box(
        modifier.clipToBounds().then(
            if (focused) Modifier.border(1.dp, Brand.Mint.copy(alpha = 0.45f)) else Modifier
        )
    ) {
        AndroidView(
            factory = { ctx ->
                TerminalCanvasView(ctx, modifiers).also { v ->
                    v.setFontSize(fontSizeSp)
                    onView(v)
                }
            },
            update = { v ->
                v.gestureListener = gestures
                v.onTouched = onTouched
                v.keepScreenOn = keepScreenOn
                v.setFontSize(fontSizeSp)
                if (session != null) v.attach(session) else v.detach()
            },
            onRelease = { v ->
                v.detach()
                onView(null)
            },
            modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp).clipToBounds(),
        )
        when (state.status) {
            SessionStatus.CONNECTING -> if (state.hostKeyQuestion == null && session != null) StatusCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = Brand.Mint)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("Connecting to ${session.host.label}", fontWeight = FontWeight.SemiBold)
                        Text(session.host.displayAddress, fontFamily = MonoFamily, fontSize = 12.sp, color = Brand.Muted)
                    }
                }
            }
            SessionStatus.FAILED, SessionStatus.DISCONNECTED -> if (session != null) StatusCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(if (state.status == SessionStatus.FAILED) "Couldn't connect" else "Disconnected", fontWeight = FontWeight.SemiBold)
                    state.message?.let { Text(it, color = Brand.Muted, style = MaterialTheme.typography.bodySmall) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { session.connect() },
                            colors = ButtonDefaults.buttonColors(containerColor = Brand.Mint, contentColor = Brand.Ink),
                        ) { Text("Reconnect") }
                        OutlinedButton(onClick = { SessionManager.close(session.id) }) { Text("Close tab") }
                    }
                }
            }
            SessionStatus.CONNECTED -> {}
        }
    }
}

/** Shown in the empty right pane of split screen: pick an open tab or connect a host there. */
@Composable
private fun PanePicker(
    hosts: List<Host>,
    openSessions: List<SshTerminalSession>,
    onPickSession: (SshTerminalSession) -> Unit,
    onPickHost: (Host) -> Unit,
    modifier: Modifier,
) {
    LazyColumn(modifier.background(Brand.Ink).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Text("Show in this pane", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 4.dp)) }
        if (openSessions.isNotEmpty()) {
            item { Text("OPEN TABS", style = MaterialTheme.typography.labelMedium, color = Brand.Muted) }
            items(openSessions, key = { "s-" + it.id }) { s ->
                PickRow(s.host.label, s.host.displayAddress, s.host.colorIndex) { onPickSession(s) }
            }
        }
        item { Text("CONNECT", style = MaterialTheme.typography.labelMedium, color = Brand.Muted, modifier = Modifier.padding(top = 4.dp)) }
        items(hosts, key = { "h-" + it.id }) { h -> PickRow(h.label, h.displayAddress, h.colorIndex) { onPickHost(h) } }
    }
}

@Composable
private fun PickRow(title: String, subtitle: String, colorIndex: Int, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Brand.Surface).clickable(onClick = onClick).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LetterAvatar(title, Brand.hostColor(colorIndex), size = 34.dp)
        Spacer(Modifier.width(10.dp))
        Column {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, fontFamily = MonoFamily, fontSize = 11.sp, color = Brand.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun SessionTab(
    s: SshTerminalSession,
    selected: Boolean,
    visible: Boolean,
    paneBadge: String?,
    onClick: () -> Unit,
    onClose: () -> Unit,
) {
    val st by s.state.collectAsState()
    val color = Brand.hostColor(s.host.colorIndex)
    val dot = when (st.status) {
        SessionStatus.CONNECTED -> Brand.Mint
        SessionStatus.CONNECTING -> Brand.Amber
        else -> Brand.Coral
    }
    Column(
        Modifier
            .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp, bottomStart = 4.dp, bottomEnd = 4.dp))
            .background(if (selected) Brand.SurfaceHighest else if (visible) Brand.SurfaceHigh else Color.Transparent)
            .clickable(onClick = onClick),
    ) {
        Row(
            Modifier.padding(start = 10.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(8.dp).clip(RoundedCornerShape(50)).background(dot))
            Spacer(Modifier.width(6.dp))
            if (paneBadge != null) {
                Text(paneBadge, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Brand.Ink,
                    modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(color).padding(horizontal = 4.dp))
                Spacer(Modifier.width(6.dp))
            }
            Text(
                s.host.label, maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) MaterialTheme.colorScheme.onSurface else Brand.Muted,
                modifier = Modifier.widthIn(max = 140.dp),
            )
            IconButton(onClick = onClose, modifier = Modifier.size(30.dp)) {
                Icon(Icons.Filled.Close, "Close ${s.host.label}", modifier = Modifier.size(14.dp), tint = Brand.Muted)
            }
        }
        Box(
            Modifier.height(3.dp).fillMaxWidth()
                .background(if (selected) color else Color.Transparent)
        )
    }
}

@Composable
private fun StatusCard(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .clip(RoundedCornerShape(20.dp))
                .background(Brand.SurfaceHigh)
                .border(1.dp, Brand.Outline, RoundedCornerShape(20.dp))
                .padding(18.dp)
        ) { content() }
    }
}

@Composable
private fun SheetAction(label: String, onClick: () -> Unit) {
    Text(
        label,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 24.dp, vertical = 16.dp),
        style = MaterialTheme.typography.bodyLarge,
    )
}

private fun paste(context: Context, session: SshTerminalSession?) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val text = cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString() ?: return
    session?.emulator?.paste(text)
}

private fun copyToClipboard(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("SSHnell", text))
}

private fun changeFont(repo: Repository, delta: Int, current: Int) {
    val next = (current + delta).coerceIn(TerminalCanvasView.MIN_FONT, TerminalCanvasView.MAX_FONT)
    repo.updateSettings { it.copy(fontSizeSp = next) }
}
