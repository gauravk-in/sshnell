package app.sshnell.ui.terminal

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sshnell.terminal.Suggestion
import app.sshnell.terminal.SuggestionKind
import app.sshnell.ui.theme.Brand
import app.sshnell.ui.theme.MonoFamily

/**
 * The command line above the keys. With nothing typed it shows your pinned commands (edit them with
 * "+" and long-press → Remove). While typing it shows autocomplete from history, snippets and common
 * commands. Tap a chip to insert it, long-press for Run now / Pin / Remove.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CommandBar(
    input: String,
    suggestions: List<Suggestion>,
    pinned: List<String>,
    onInsert: (String) -> Unit,
    onRun: (String) -> Unit,
    onPin: (String) -> Unit,
    onUnpin: (String) -> Unit,
) {
    var adding by remember { mutableStateOf<String?>(null) }
    val showPinned = input.isEmpty()

    LazyRow(
        Modifier.fillMaxWidth().background(Brand.Surface).padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        contentPadding = PaddingValues(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showPinned) {
            items(pinned, key = { "p-$it" }) { cmd ->
                CommandChip(
                    text = cmd, icon = Icons.Outlined.PushPin, iconTint = Brand.Mint,
                    isPinned = true, onInsert = onInsert, onRun = onRun, onPin = onPin, onUnpin = onUnpin,
                )
            }
            item(key = "add") {
                Row(
                    Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .border(1.dp, Brand.Outline, RoundedCornerShape(10.dp))
                        .combinedClickable(onClick = { adding = "" })
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.Add, null, tint = Brand.Mint, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add", fontSize = 12.sp, color = Brand.Mint)
                }
            }
        } else {
            items(suggestions, key = { it.kind.name + it.text }) { s ->
                CommandChip(
                    text = s.text,
                    icon = when (s.kind) {
                        SuggestionKind.HISTORY -> Icons.Outlined.History
                        SuggestionKind.SNIPPET -> Icons.Outlined.Bookmark
                        SuggestionKind.COMMAND -> Icons.Outlined.Terminal
                    },
                    iconTint = if (s.kind == SuggestionKind.SNIPPET) Brand.Sky else Brand.Muted,
                    isPinned = s.text in pinned, onInsert = onInsert, onRun = onRun, onPin = onPin, onUnpin = onUnpin,
                )
            }
            if (input.isNotBlank() && input.trim() !in pinned) item(key = "pin-input") {
                Row(
                    Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .border(1.dp, Brand.Outline, RoundedCornerShape(10.dp))
                        .combinedClickable(onClick = { onPin(input.trim()) })
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.PushPin, null, tint = Brand.Mint, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Pin this", fontSize = 12.sp, color = Brand.Mint)
                }
            }
        }
    }

    adding?.let { initial ->
        var text by remember { mutableStateOf(initial) }
        AlertDialog(
            onDismissRequest = { adding = null },
            title = { Text("Add to command bar") },
            text = {
                Column {
                    OutlinedTextField(
                        text, { text = it }, singleLine = true, label = { Text("Command") },
                        textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFamily),
                    )
                    Text(
                        "Tip: long-press any chip to remove it, or manage the list in Settings.",
                        style = MaterialTheme.typography.bodySmall, color = Brand.Muted, modifier = Modifier.padding(top = 8.dp),
                    )
                }
            },
            confirmButton = { TextButton(enabled = text.isNotBlank(), onClick = { onPin(text.trim()); adding = null }) { Text("Add") } },
            dismissButton = { TextButton(onClick = { adding = null }) { Text("Cancel") } },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CommandChip(
    text: String,
    icon: ImageVector,
    iconTint: Color,
    isPinned: Boolean,
    onInsert: (String) -> Unit,
    onRun: (String) -> Unit,
    onPin: (String) -> Unit,
    onUnpin: (String) -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(Brand.SurfaceHighest)
                .combinedClickable(onClick = { onInsert(text) }, onLongClick = { menu = true })
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, null, tint = iconTint, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(6.dp))
            Text(text.take(48), fontFamily = MonoFamily, fontSize = 12.sp, maxLines = 1)
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(text = { Text("Run now") }, onClick = { menu = false; onRun(text) })
            DropdownMenuItem(text = { Text("Insert") }, onClick = { menu = false; onInsert(text) })
            if (isPinned) DropdownMenuItem(text = { Text("Remove from bar", color = Brand.Coral) }, onClick = { menu = false; onUnpin(text) })
            else DropdownMenuItem(text = { Text("Pin to bar") }, onClick = { menu = false; onPin(text) })
        }
    }
}
