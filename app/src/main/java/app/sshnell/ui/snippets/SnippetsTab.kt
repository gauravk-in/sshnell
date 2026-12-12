package app.sshnell.ui.snippets

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sshnell.data.HistoryEntry
import app.sshnell.data.Host
import app.sshnell.data.Repository
import app.sshnell.data.Snippet
import app.sshnell.ui.SectionLabel
import app.sshnell.ui.theme.Brand
import app.sshnell.ui.theme.MonoFamily

@Composable
fun SnippetsTab(
    repo: Repository,
    snippets: List<Snippet>,
    history: List<HistoryEntry>,
    hosts: List<Host>,
    onRun: (Host, String) -> Unit,
) {
    var editing by remember { mutableStateOf<Snippet?>(null) }
    var creating by remember { mutableStateOf(false) }
    val recent = history.sortedByDescending { it.lastUsed }.distinctBy { it.command }.take(30)

    Box(Modifier.fillMaxSize()) {
        LazyColumn(contentPadding = PaddingValues(bottom = 96.dp, top = 4.dp)) {
            item { SectionLabel("Snippets") }
            items(snippets, key = { it.id }) { s ->
                CommandRow(
                    title = s.name, command = s.command, hosts = hosts,
                    onClick = { editing = s }, onRun = onRun,
                )
            }
            if (recent.isNotEmpty()) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SectionLabel("Recent commands", Modifier.weight(1f))
                        TextButton(onClick = { repo.clearHistory() }) { Text("Clear", color = Brand.Muted) }
                    }
                }
                items(recent, key = { "h-" + it.command + it.hostId }) { h ->
                    CommandRow(
                        title = null, command = h.command, hosts = hosts,
                        onClick = null, onRun = onRun,
                        extra = {
                            IconButton(onClick = { repo.upsertSnippet(Snippet(name = h.command.take(28), command = h.command)) }) {
                                Icon(Icons.Outlined.BookmarkAdd, "Save as snippet", tint = Brand.Muted)
                            }
                            IconButton(onClick = { repo.deleteHistory(h.command) }) {
                                Icon(Icons.Outlined.Close, "Forget", tint = Brand.Muted)
                            }
                        },
                    )
                }
            }
        }
        ExtendedFloatingActionButton(
            onClick = { creating = true }, icon = { Icon(Icons.Filled.Add, null) }, text = { Text("New snippet") },
            containerColor = Brand.Mint, contentColor = Brand.Ink,
            modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp),
        )
    }

    if (creating || editing != null) {
        SnippetDialog(
            initial = editing,
            onSave = { repo.upsertSnippet(it); editing = null; creating = false },
            onDelete = editing?.let { e -> { repo.deleteSnippet(e.id); editing = null } },
            onDismiss = { editing = null; creating = false },
        )
    }
}

@Composable
private fun CommandRow(
    title: String?,
    command: String,
    hosts: List<Host>,
    onClick: (() -> Unit)?,
    onRun: (Host, String) -> Unit,
    extra: @Composable () -> Unit = {},
) {
    var pick by remember { mutableStateOf(false) }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Brand.Surface)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            if (title != null) Text(title, style = MaterialTheme.typography.titleSmall)
            Text(command, fontFamily = MonoFamily, fontSize = 12.sp, color = if (title == null) MaterialTheme.colorScheme.onSurface else Brand.Muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        extra()
        Box {
            IconButton(onClick = { pick = true }, enabled = hosts.isNotEmpty()) { Icon(Icons.Filled.PlayArrow, "Run on…", tint = Brand.Mint) }
            DropdownMenu(expanded = pick, onDismissRequest = { pick = false }) {
                Text("Run on", style = MaterialTheme.typography.labelMedium, color = Brand.Muted, modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
                hosts.forEach { h -> DropdownMenuItem(text = { Text(h.label) }, onClick = { pick = false; onRun(h, command) }) }
            }
        }
    }
}

@Composable
private fun SnippetDialog(initial: Snippet?, onSave: (Snippet) -> Unit, onDelete: (() -> Unit)?, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var command by remember { mutableStateOf(initial?.command ?: "") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "New snippet" else "Edit snippet") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true)
                OutlinedTextField(
                    command, { command = it }, label = { Text("Command") }, minLines = 2,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFamily),
                )
                Text("Snippets show up in autocomplete and in the quick-command widget.", style = MaterialTheme.typography.bodySmall, color = Brand.Muted)
            }
        },
        confirmButton = {
            TextButton(enabled = command.isNotBlank(), onClick = {
                onSave((initial ?: Snippet(name = "", command = "")).copy(name = name.ifBlank { command.take(28) }, command = command.trim()))
            }) { Text("Save") }
        },
        dismissButton = {
            Row {
                if (onDelete != null) TextButton(onClick = onDelete) { Text("Delete", color = Brand.Coral) }
                Spacer(Modifier.width(4.dp))
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}
