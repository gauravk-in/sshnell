package app.sshnell.ui.terminal

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Terminal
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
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
import app.sshnell.data.Repository
import app.sshnell.terminal.Autocomplete
import app.sshnell.terminal.KeyInput
import app.sshnell.terminal.Modifiers
import app.sshnell.terminal.SessionManager
import app.sshnell.terminal.SessionState
import app.sshnell.terminal.SessionStatus
import app.sshnell.terminal.SshTerminalSession
import app.sshnell.terminal.Suggestion
import app.sshnell.terminal.SuggestionKind
import app.sshnell.terminal.TerminalCanvasView
import app.sshnell.terminal.TerminalGestureListener
import app.sshnell.terminal.TerminalTheme
import app.sshnell.ui.theme.Brand
import app.sshnell.ui.theme.MonoFamily

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TerminalScreen(onBack: () -> Unit, onNewConnection: () -> Unit) {
    val context = LocalContext.current
    val repo = remember { Repository.get(context) }
    val data by repo.data.collectAsStateWithLifecycle()
    val sessions by SessionManager.sessions.collectAsStateWithLifecycle()
    val activeId by SessionManager.activeId.collectAsStateWithLifecycle()
    val session = sessions.firstOrNull { it.id == activeId } ?: sessions.firstOrNull()
    val state by (session?.state ?: remember { kotlinx.coroutines.flow.MutableStateFlow(SessionState()) }).collectAsState()

    val modifiers = remember { Modifiers() }
    var composerOpen by rememberSaveable { mutableStateOf(data.settings.composerByDefault) }
    var composer by remember { mutableStateOf(TextFieldValue("")) }
    var showActions by remember { mutableStateOf(false) }
    var showHelp by remember { mutableStateOf(false) }
    var selectText by remember { mutableStateOf<String?>(null) }
    var menu by remember { mutableStateOf(false) }
    val composerFocus = remember { FocusRequester() }

    val termView = remember {
        TerminalCanvasView(context, modifiers).apply { setFontSize(data.settings.fontSizeSp) }
    }

    LaunchedEffect(sessions.isEmpty()) { if (sessions.isEmpty()) onBack() }
    LaunchedEffect(session?.id) { session?.let { termView.attach(it) } }
    LaunchedEffect(data.settings.keepScreenOn) { termView.keepScreenOn = data.settings.keepScreenOn }
    DisposableEffect(Unit) { onDispose { termView.detach() } }

    termView.gestureListener = object : TerminalGestureListener {
        override fun onDoubleTap() { session?.let { KeyInput.sendKey(it, KeyEvent.KEYCODE_TAB, modifiers) } }
        override fun onTwoFingerTap() { session?.let { KeyInput.sendKey(it, KeyEvent.KEYCODE_ESCAPE, null) } }
        override fun onTwoFingerSwipe(direction: Int) { SessionManager.cycle(direction) }
        override fun onLongPress() { showActions = true }
        override fun onFontSizeChanged(sp: Int) { repo.updateSettings { it.copy(fontSizeSp = sp) } }
    }

    BackHandler { onBack() }

    val suggestionInput: String? = when {
        state.alternateScreen -> null
        composerOpen -> composer.text
        state.lineKnown -> state.currentLine
        else -> null
    }
    val suggestions = remember(suggestionInput, data.history, data.snippets, session?.host?.id) {
        suggestionInput?.let { Autocomplete.suggest(it, session?.host?.id, data.history, data.snippets) } ?: emptyList()
    }

    fun sendComposer() {
        val s = session ?: return
        val text = composer.text
        if (text.isBlank()) { s.sendText("\r"); return }
        s.runCommand(text)
        composer = TextFieldValue("")
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(Color(TerminalTheme.background))
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        // ---- Tabs ---------------------------------------------------------------------------
        Row(
            Modifier.fillMaxWidth().background(Brand.Surface).padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Hosts") }
            val listState = rememberLazyListState()
            LazyRow(
                state = listState,
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(end = 4.dp),
            ) {
                items(sessions, key = { it.id }) { s ->
                    SessionTab(s, selected = s.id == session?.id, onClick = { SessionManager.setActive(s.id) }, onClose = { SessionManager.close(s.id) })
                }
            }
            IconButton(onClick = onNewConnection) { Icon(Icons.Filled.Add, "New connection", tint = Brand.Mint) }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "More") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Paste") }, onClick = { menu = false; paste(context, session) })
                    DropdownMenuItem(text = { Text("Select text…") }, onClick = { menu = false; selectText = termView.transcriptText() })
                    DropdownMenuItem(text = { Text("Bigger text") }, onClick = { menu = false; changeFont(termView, repo, +1, data.settings.fontSizeSp) })
                    DropdownMenuItem(text = { Text("Smaller text") }, onClick = { menu = false; changeFont(termView, repo, -1, data.settings.fontSizeSp) })
                    DropdownMenuItem(
                        text = { Text(if (data.settings.keepScreenOn) "Let screen sleep" else "Keep screen on") },
                        onClick = { menu = false; repo.updateSettings { it.copy(keepScreenOn = !it.keepScreenOn) } },
                    )
                    DropdownMenuItem(text = { Text("Gestures & keys") }, onClick = { menu = false; showHelp = true })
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

        // ---- Terminal -----------------------------------------------------------------------
        Box(Modifier.weight(1f).fillMaxWidth()) {
            AndroidView(
                factory = { termView },
                modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp),
            )
            when (state.status) {
                SessionStatus.CONNECTING -> if (state.hostKeyQuestion == null) StatusCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = Brand.Mint)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text("Connecting to ${session?.host?.label ?: ""}", fontWeight = FontWeight.SemiBold)
                            Text(session?.host?.displayAddress ?: "", fontFamily = MonoFamily, fontSize = 12.sp, color = Brand.Muted)
                        }
                    }
                }
                SessionStatus.FAILED, SessionStatus.DISCONNECTED -> StatusCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(if (state.status == SessionStatus.FAILED) "Couldn't connect" else "Disconnected", fontWeight = FontWeight.SemiBold)
                        state.message?.let { Text(it, color = Brand.Muted, style = MaterialTheme.typography.bodySmall) }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { session?.connect() },
                                colors = ButtonDefaults.buttonColors(containerColor = Brand.Mint, contentColor = Brand.Ink),
                            ) { Text("Reconnect") }
                            OutlinedButton(onClick = { session?.let { SessionManager.close(it.id) } }) { Text("Close tab") }
                        }
                    }
                }
                SessionStatus.CONNECTED -> {}
            }
        }

        // ---- Suggestions --------------------------------------------------------------------
        if (suggestions.isNotEmpty()) {
            SuggestionStrip(
                suggestions = suggestions,
                onPick = { sug ->
                    if (composerOpen) {
                        composer = TextFieldValue(sug.text, TextRange(sug.text.length))
                    } else {
                        session?.replaceLine(sug.text, execute = false)
                    }
                },
                onRun = { sug ->
                    session?.runCommand(sug.text)
                    composer = TextFieldValue("")
                },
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

        ExtraKeysBar(
            session = session,
            modifiers = modifiers,
            composerOpen = composerOpen,
            onToggleComposer = {
                composerOpen = !composerOpen
                if (!composerOpen) termView.showKeyboard()
            },
        )
    }

    // ---- Dialogs & sheets -------------------------------------------------------------------
    state.hostKeyQuestion?.let { q ->
        AlertDialog(
            onDismissRequest = {},
            title = { Text(if (q.previousFingerprint != null) "Host key changed!" else "Trust this server?") },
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
            confirmButton = { TextButton(onClick = { session?.answerHostKey(true) }) { Text(if (q.previousFingerprint != null) "Trust new key" else "Trust") } },
            dismissButton = { TextButton(onClick = { session?.answerHostKey(false) }) { Text("Cancel") } },
        )
    }

    if (showActions) {
        ModalBottomSheet(onDismissRequest = { showActions = false }, containerColor = Brand.Surface) {
            Column(Modifier.padding(bottom = 24.dp)) {
                SheetAction("Paste") { showActions = false; paste(context, session) }
                SheetAction("Select & copy text") { showActions = false; selectText = termView.transcriptText() }
                SheetAction("Copy visible screen") { showActions = false; copyToClipboard(context, termView.visibleText()) }
                SheetAction(if (composerOpen) "Hide command composer" else "Open command composer") { showActions = false; composerOpen = !composerOpen }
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
                    "Two-finger swipe ←/→" to "Switch session tab",
                    "Drag up/down" to "Scroll back; arrow keys in vim, less, htop",
                    "Drag left/right" to "Move the cursor like a trackpad",
                    "Pinch" to "Text size",
                    "Long press" to "Paste, copy, select text",
                    "CTRL / ALT" to "Tap: next key only. Tap twice: lock. Third tap: off",
                    "Hold an arrow" to "Auto-repeat",
                    "Suggestion chip" to "Tap to insert, long-press to run now",
                    "✎ key" to "Command composer with your phone keyboard's autocorrect off",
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
private fun SessionTab(s: SshTerminalSession, selected: Boolean, onClick: () -> Unit, onClose: () -> Unit) {
    val st by s.state.collectAsState()
    val color = Brand.hostColor(s.host.colorIndex)
    val dot = when (st.status) {
        SessionStatus.CONNECTED -> Brand.Mint
        SessionStatus.CONNECTING -> Brand.Amber
        else -> Brand.Coral
    }
    Row(
        Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) Brand.SurfaceHighest else Color.Transparent)
            .border(1.dp, if (selected) color.copy(alpha = 0.5f) else Brand.Outline, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(start = 10.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(8.dp).clip(RoundedCornerShape(50)).background(dot))
        Spacer(Modifier.width(6.dp))
        Text(
            s.host.label, maxLines = 1, overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) MaterialTheme.colorScheme.onSurface else Brand.Muted,
            modifier = Modifier.widthIn(max = 120.dp),
        )
        IconButton(onClick = onClose, modifier = Modifier.size(28.dp)) {
            Icon(Icons.Filled.Close, "Close", modifier = Modifier.size(14.dp), tint = Brand.Muted)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SuggestionStrip(suggestions: List<Suggestion>, onPick: (Suggestion) -> Unit, onRun: (Suggestion) -> Unit) {
    LazyRow(
        Modifier.fillMaxWidth().background(Brand.Surface).padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        contentPadding = PaddingValues(horizontal = 8.dp),
    ) {
        items(suggestions, key = { it.kind.name + it.text }) { s ->
            Row(
                Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(Brand.SurfaceHighest)
                    .combinedClickable(onClick = { onPick(s) }, onLongClick = { onRun(s) })
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    when (s.kind) {
                        SuggestionKind.HISTORY -> Icons.Outlined.History
                        SuggestionKind.SNIPPET -> Icons.Outlined.Bookmark
                        SuggestionKind.COMMAND -> Icons.Outlined.Terminal
                    },
                    null, tint = if (s.kind == SuggestionKind.SNIPPET) Brand.Sky else Brand.Muted, modifier = Modifier.size(14.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(s.text.take(48), fontFamily = MonoFamily, fontSize = 12.sp, maxLines = 1)
            }
        }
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

private fun changeFont(view: TerminalCanvasView, repo: Repository, delta: Int, current: Int) {
    val next = (current + delta).coerceIn(TerminalCanvasView.MIN_FONT, TerminalCanvasView.MAX_FONT)
    view.setFontSize(next)
    repo.updateSettings { it.copy(fontSizeSp = next) }
}
