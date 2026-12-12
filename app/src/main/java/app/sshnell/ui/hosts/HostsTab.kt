package app.sshnell.ui.hosts

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Password
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import app.sshnell.data.AuthType
import app.sshnell.data.Host
import app.sshnell.data.SshKey
import app.sshnell.ui.EmptyState
import app.sshnell.ui.LetterAvatar
import app.sshnell.ui.Pill
import app.sshnell.ui.theme.Brand
import app.sshnell.ui.theme.MonoFamily

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HostsTab(
    hosts: List<Host>,
    keys: List<SshKey>,
    activeHostIds: Set<String>,
    onConnect: (Host) -> Unit,
    onEdit: (String?) -> Unit,
    onDelete: (Host) -> Unit,
    onDuplicate: (Host) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var confirmDelete by remember { mutableStateOf<Host?>(null) }
    val filtered = hosts
        .filter { query.isBlank() || it.label.contains(query, true) || it.hostname.contains(query, true) || it.username.contains(query, true) }
        .sortedWith(compareByDescending<Host> { it.lastConnected }.thenBy { it.label.lowercase() })

    Box(Modifier.fillMaxSize()) {
        if (hosts.isEmpty()) {
            EmptyState(
                Icons.Outlined.Dns,
                "Add your first server",
                "Save a host once, then connect with a single tap. Use a password or one of your SSH keys.",
                Modifier.align(Alignment.Center),
            )
        } else {
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (hosts.size > 4) item {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        leadingIcon = { Icon(Icons.Outlined.Search, null) },
                        placeholder = { Text("Search hosts") },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = Brand.Outline),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                items(filtered, key = { it.id }) { host ->
                    HostCard(
                        host = host,
                        keyName = keys.firstOrNull { it.id == host.keyId }?.name,
                        viaLabel = hosts.firstOrNull { it.id == host.jumpHostId }?.label,
                        live = host.id in activeHostIds,
                        onClick = { onConnect(host) },
                        onEdit = { onEdit(host.id) },
                        onDuplicate = { onDuplicate(host) },
                        onDelete = { confirmDelete = host },
                    )
                }
            }
        }
        ExtendedFloatingActionButton(
            onClick = { onEdit(null) },
            icon = { Icon(Icons.Filled.Add, null) },
            text = { Text("New host") },
            containerColor = Brand.Mint,
            contentColor = Brand.Ink,
            modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp),
        )
    }

    confirmDelete?.let { h ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("Delete ${h.label}?") },
            text = { Text("The saved connection details are removed from this device. Keys are kept.") },
            confirmButton = { TextButton(onClick = { onDelete(h); confirmDelete = null }) { Text("Delete", color = Brand.Coral) } },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("Cancel") } },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HostCard(
    host: Host,
    keyName: String?,
    viaLabel: String?,
    live: Boolean,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    val color = Brand.hostColor(host.colorIndex)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Brand.Surface)
            .combinedClickable(onClick = onClick, onLongClick = { menu = true })
            .padding(start = 14.dp, top = 14.dp, bottom = 14.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LetterAvatar(host.label, color)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(host.label, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (live) {
                    Spacer(Modifier.width(8.dp))
                    Pill("live")
                }
            }
            Text(host.displayAddress, fontFamily = MonoFamily, style = MaterialTheme.typography.bodySmall, color = Brand.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                Icon(
                    if (host.authType == AuthType.KEY) Icons.Outlined.Key else Icons.Outlined.Password,
                    null, tint = Brand.Muted, modifier = Modifier.size(14.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    if (host.authType == AuthType.KEY) (keyName ?: "missing key") else "password",
                    style = MaterialTheme.typography.labelSmall, color = Brand.Muted,
                )
                if (viaLabel != null) {
                    Spacer(Modifier.width(10.dp))
                    Icon(Icons.Outlined.Route, null, tint = Brand.Sky, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("via $viaLabel", style = MaterialTheme.typography.labelSmall, color = Brand.Sky, maxLines = 1)
                }
            }
        }
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "More", tint = Brand.Muted) }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("Connect") }, onClick = { menu = false; onClick() })
                DropdownMenuItem(text = { Text("Edit") }, onClick = { menu = false; onEdit() })
                DropdownMenuItem(text = { Text("Duplicate") }, onClick = { menu = false; onDuplicate() })
                DropdownMenuItem(text = { Text("Delete", color = Brand.Coral) }, onClick = { menu = false; onDelete() })
            }
        }
    }
}
