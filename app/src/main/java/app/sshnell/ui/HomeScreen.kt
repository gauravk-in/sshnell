package app.sshnell.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.sshnell.data.Host
import app.sshnell.data.Repository
import app.sshnell.terminal.SessionManager
import app.sshnell.ui.hosts.HostsTab
import app.sshnell.ui.keys.KeysTab
import app.sshnell.ui.snippets.SnippetsTab
import app.sshnell.ui.theme.Brand

private data class TabItem(val label: String, val icon: ImageVector)

private val tabs = listOf(
    TabItem("Hosts", Icons.Outlined.Dns),
    TabItem("Keys", Icons.Outlined.Key),
    TabItem("Snippets", Icons.Outlined.Code),
)

@Composable
fun HomeScreen(
    onConnect: (Host, String?) -> Unit,
    onEditHost: (String?) -> Unit,
    onOpenTerminal: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val context = LocalContext.current
    val repo = remember { Repository.get(context) }
    val data by repo.data.collectAsStateWithLifecycle()
    val sessions by SessionManager.sessions.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val snackbar = remember { SnackbarHostState() }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            Column(Modifier.statusBarsPadding().padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(Brand.Mint),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Filled.Bolt, null, tint = Brand.Ink, modifier = Modifier.size(22.dp)) }
                    Spacer(Modifier.width(10.dp))
                    Text("SSHnell", style = MaterialTheme.typography.headlineMedium)
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = onOpenSettings) { Icon(Icons.Outlined.Settings, "Settings", tint = Brand.Muted) }
                }
                if (sessions.isNotEmpty()) {
                    Spacer(Modifier.padding(top = 12.dp))
                    ActiveSessionsBanner(count = sessions.size, names = sessions.joinToString(" · ") { it.host.label }, onClick = onOpenTerminal)
                }
            }
        },
        bottomBar = {
            NavigationBar(containerColor = Brand.Surface, tonalElevation = 0.dp) {
                tabs.forEachIndexed { i, t ->
                    NavigationBarItem(
                        selected = tab == i,
                        onClick = { tab = i },
                        icon = { Icon(t.icon, null) },
                        label = { Text(t.label) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = Brand.Ink,
                            indicatorColor = Brand.Mint,
                            selectedTextColor = Brand.Mint,
                        ),
                    )
                }
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when (tab) {
                0 -> HostsTab(
                    hosts = data.hosts,
                    keys = data.keys,
                    activeHostIds = sessions.map { it.host.id }.toSet(),
                    onConnect = { onConnect(it, null) },
                    onEdit = onEditHost,
                    onDelete = { h -> repo.deleteHost(h.id); Shortcuts.remove(context, h.id) },
                    onDuplicate = { h -> repo.upsertHost(h.copy(id = app.sshnell.data.newId(), label = h.label + " copy", lastConnected = 0)) },
                )
                1 -> KeysTab(repo = repo, keys = data.keys, hosts = data.hosts, snackbar = snackbar)
                2 -> SnippetsTab(
                    repo = repo,
                    snippets = data.snippets,
                    history = data.history,
                    hosts = data.hosts,
                    onRun = { host, cmd -> onConnect(host, cmd) },
                )
            }
        }
    }
}

@Composable
private fun ActiveSessionsBanner(count: Int, names: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Brand.Mint.copy(alpha = 0.12f))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(10.dp).clip(RoundedCornerShape(50)).background(Brand.Mint))
        Column(Modifier.weight(1f)) {
            Text(
                if (count == 1) "1 live session" else "$count live sessions",
                color = Brand.Mint, fontWeight = FontWeight.SemiBold,
            )
            Text(names, style = MaterialTheme.typography.bodySmall, color = Brand.Muted, maxLines = 1)
        }
        Icon(Icons.AutoMirrored.Filled.ArrowForward, null, tint = Brand.Mint)
    }
}
