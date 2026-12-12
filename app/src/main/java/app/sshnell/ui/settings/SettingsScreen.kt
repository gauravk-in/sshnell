package app.sshnell.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.sshnell.BuildConfig
import app.sshnell.data.Repository
import app.sshnell.data.defaultPinnedCommands
import app.sshnell.terminal.TerminalCanvasView
import app.sshnell.ui.SectionLabel
import app.sshnell.ui.theme.Brand
import app.sshnell.ui.theme.MonoFamily

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val repo = remember { Repository.get(context) }
    val data by repo.data.collectAsStateWithLifecycle()
    val s = data.settings
    var newCommand by remember { mutableStateOf("") }
    var confirmClear by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding).imePadding(),
            contentPadding = PaddingValues(bottom = 40.dp),
        ) {
            item { SectionLabel("Terminal panels") }
            item {
                ToggleRow("Shortcut keys bar", "Esc, Tab, Ctrl, Alt, arrows, ^C and friends", s.showKeysBar) { v ->
                    repo.updateSettings { it.copy(showKeysBar = v) }
                }
            }
            item {
                ToggleRow("Command bar", "Pinned commands, plus autocomplete while you type", s.showCommandBar) { v ->
                    repo.updateSettings { it.copy(showCommandBar = v) }
                }
            }
            item {
                ToggleRow("Open composer by default", "Type commands in a normal text box, then send", s.composerByDefault) { v ->
                    repo.updateSettings { it.copy(composerByDefault = v) }
                }
            }

            item { SectionLabel("Display") }
            item {
                Column(Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Text size", modifier = Modifier.weight(1f))
                        Text("${s.fontSizeSp} sp", fontFamily = MonoFamily, color = Brand.Muted)
                    }
                    Slider(
                        value = s.fontSizeSp.toFloat(),
                        onValueChange = { v -> repo.updateSettings { it.copy(fontSizeSp = v.toInt()) } },
                        valueRange = TerminalCanvasView.MIN_FONT.toFloat()..TerminalCanvasView.MAX_FONT.toFloat(),
                        steps = TerminalCanvasView.MAX_FONT - TerminalCanvasView.MIN_FONT - 1,
                        colors = SliderDefaults.colors(thumbColor = Brand.Mint, activeTrackColor = Brand.Mint),
                    )
                    Text("Tip: pinch the terminal to change it on the fly.", style = MaterialTheme.typography.bodySmall, color = Brand.Muted)
                }
            }
            item {
                ToggleRow("Keep screen on", "While a terminal is visible", s.keepScreenOn) { v ->
                    repo.updateSettings { it.copy(keepScreenOn = v) }
                }
            }

            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SectionLabel("Command bar", Modifier.weight(1f))
                    TextButton(onClick = { repo.updateSettings { it.copy(pinnedCommands = defaultPinnedCommands()) } }) {
                        Text("Reset", color = Brand.Muted)
                    }
                }
            }
            itemsIndexed(s.pinnedCommands, key = { _, c -> "pin-$c" }) { i, cmd ->
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 3.dp)
                        .clip(RoundedCornerShape(14.dp)).background(Brand.Surface)
                        .padding(start = 14.dp, end = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(cmd, fontFamily = MonoFamily, fontSize = 13.sp, modifier = Modifier.weight(1f), maxLines = 1)
                    IconButton(enabled = i > 0, onClick = { repo.movePinned(cmd, -1) }) { Icon(Icons.Filled.KeyboardArrowUp, "Move up") }
                    IconButton(enabled = i < s.pinnedCommands.lastIndex, onClick = { repo.movePinned(cmd, +1) }) { Icon(Icons.Filled.KeyboardArrowDown, "Move down") }
                    IconButton(onClick = { repo.unpinCommand(cmd) }) { Icon(Icons.Outlined.Delete, "Remove", tint = Brand.Coral) }
                }
            }
            item {
                Row(Modifier.padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        newCommand, { newCommand = it }, singleLine = true, label = { Text("Add a command") },
                        textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFamily),
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    IconButton(enabled = newCommand.isNotBlank(), onClick = { repo.pinCommand(newCommand); newCommand = "" }) {
                        Icon(Icons.Filled.Add, "Add", tint = Brand.Mint)
                    }
                }
            }

            item { SectionLabel("Data") }
            item {
                TextButton(onClick = { confirmClear = true }, modifier = Modifier.padding(horizontal = 8.dp)) {
                    Text("Clear command history (${data.history.size})", color = Brand.Coral)
                }
            }
            item {
                Text(
                    "SSHnell ${BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.bodySmall, color = Brand.Muted,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                )
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Clear history?") },
            text = { Text("Autocomplete will forget the commands you've run. Snippets and pinned commands stay.") },
            confirmButton = { TextButton(onClick = { repo.clearHistory(); confirmClear = false }) { Text("Clear", color = Brand.Coral) } },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun ToggleRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Brand.Muted)
        }
        Switch(
            checked = checked, onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedTrackColor = Brand.Mint, checkedThumbColor = Brand.Ink),
        )
    }
}
