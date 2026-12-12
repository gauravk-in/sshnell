package app.sshnell.ui.hosts

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.sshnell.data.AuthType
import app.sshnell.data.Host
import app.sshnell.data.Repository
import app.sshnell.ui.SectionLabel
import app.sshnell.ui.theme.Brand

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HostEditScreen(hostId: String?, onDone: () -> Unit) {
    val context = LocalContext.current
    val repo = remember { Repository.get(context) }
    val data by repo.data.collectAsStateWithLifecycle()
    val existing = remember(hostId) { repo.host(hostId) }

    var label by rememberSaveable { mutableStateOf(existing?.label ?: "") }
    var hostname by rememberSaveable { mutableStateOf(existing?.hostname ?: "") }
    var port by rememberSaveable { mutableStateOf((existing?.port ?: 22).toString()) }
    var username by rememberSaveable { mutableStateOf(existing?.username ?: "") }
    var authType by rememberSaveable { mutableStateOf(existing?.authType ?: (if (data.keys.isNotEmpty()) AuthType.KEY else AuthType.PASSWORD)) }
    var password by rememberSaveable { mutableStateOf(existing?.password ?: "") }
    var keyId by rememberSaveable { mutableStateOf(existing?.keyId ?: data.keys.firstOrNull()?.id) }
    var colorIndex by rememberSaveable { mutableIntStateOf(existing?.colorIndex ?: (data.hosts.size % Brand.hostColors.size)) }
    var startup by rememberSaveable { mutableStateOf(existing?.startupCommand ?: "") }
    var jumpHostId by rememberSaveable { mutableStateOf(existing?.jumpHostId) }
    var showPassword by remember { mutableStateOf(false) }
    var keyMenu by remember { mutableStateOf(false) }
    var jumpMenu by remember { mutableStateOf(false) }
    // Hosts that can act as a jump host for this one (not itself, and not ones that already go through it).
    val jumpCandidates = data.hosts.filter { h ->
        h.id != existing?.id && (existing == null || repo.jumpChain(h).none { it.id == existing.id })
    }

    // Accept "user@host:port" pasted into the host field.
    fun parseAddress(input: String) {
        val m = Regex("^(?:([^@\\s]+)@)?([^:\\s]+)(?::(\\d+))?$").find(input.trim())
        if (m != null && (input.contains('@') || input.contains(':'))) {
            m.groupValues[1].takeIf { it.isNotEmpty() }?.let { username = it }
            hostname = m.groupValues[2]
            m.groupValues[3].takeIf { it.isNotEmpty() }?.let { port = it }
        } else hostname = input.trim()
    }

    val portNum = port.toIntOrNull()
    val valid = hostname.isNotBlank() && username.isNotBlank() && portNum != null && portNum in 1..65535 &&
        (authType == AuthType.PASSWORD || keyId != null)

    fun save() {
        val host = (existing ?: Host(label = "", hostname = "", username = "")).copy(
            label = label.ifBlank { hostname },
            hostname = hostname.trim(),
            port = portNum ?: 22,
            username = username.trim(),
            authType = authType,
            password = password.ifEmpty { null },
            keyId = if (authType == AuthType.KEY) keyId else null,
            colorIndex = colorIndex,
            startupCommand = startup.ifBlank { null },
            jumpHostId = jumpHostId,
        )
        repo.upsertHost(host)
        onDone()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (existing == null) "New host" else "Edit host") },
                navigationIcon = { IconButton(onClick = onDone) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = {
                    IconButton(onClick = ::save, enabled = valid) { Icon(Icons.Filled.Check, "Save", tint = if (valid) Brand.Mint else Brand.Muted) }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SectionLabel("Server", Modifier.padding(start = 0.dp))
            OutlinedTextField(label, { label = it }, label = { Text("Name") }, placeholder = { Text("e.g. homelab") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(
                hostname, { parseAddress(it) },
                label = { Text("Host or IP") }, placeholder = { Text("server.example.com or user@host:port") },
                singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(username, { username = it.trim() }, label = { Text("Username") }, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(
                    port, { port = it.filter(Char::isDigit).take(5) }, label = { Text("Port") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    isError = portNum == null || portNum !in 1..65535,
                    modifier = Modifier.width(100.dp),
                )
            }

            SectionLabel("Authentication", Modifier.padding(start = 0.dp, top = 8.dp))
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = authType == AuthType.KEY, onClick = { authType = AuthType.KEY },
                    shape = SegmentedButtonDefaults.itemShape(0, 2),
                ) { Text("SSH key") }
                SegmentedButton(
                    selected = authType == AuthType.PASSWORD, onClick = { authType = AuthType.PASSWORD },
                    shape = SegmentedButtonDefaults.itemShape(1, 2),
                ) { Text("Password") }
            }
            if (authType == AuthType.KEY) {
                if (data.keys.isEmpty()) {
                    Text("No keys yet. Generate or import one in the Keys tab, then come back.", color = Brand.Amber, style = MaterialTheme.typography.bodyMedium)
                } else {
                    ExposedDropdownMenuBox(expanded = keyMenu, onExpandedChange = { keyMenu = it }) {
                        OutlinedTextField(
                            value = data.keys.firstOrNull { it.id == keyId }?.name ?: "Choose a key",
                            onValueChange = {}, readOnly = true, label = { Text("Key") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(keyMenu) },
                            modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable),
                        )
                        ExposedDropdownMenu(expanded = keyMenu, onDismissRequest = { keyMenu = false }) {
                            data.keys.forEach { k ->
                                DropdownMenuItem(text = { Text("${k.name}  ·  ${k.type}") }, onClick = { keyId = k.id; keyMenu = false })
                            }
                        }
                    }
                }
            }
            OutlinedTextField(
                password, { password = it },
                label = { Text(if (authType == AuthType.KEY) "Password (optional fallback)" else "Password") },
                singleLine = true,
                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                trailingIcon = {
                    IconButton(onClick = { showPassword = !showPassword }) {
                        Icon(if (showPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, null)
                    }
                },
                supportingText = { Text("Stored encrypted with a key from the Android Keystore.") },
                modifier = Modifier.fillMaxWidth(),
            )

            SectionLabel("Connect via (jump host)", Modifier.padding(start = 0.dp, top = 8.dp))
            ExposedDropdownMenuBox(expanded = jumpMenu, onExpandedChange = { jumpMenu = it }) {
                OutlinedTextField(
                    value = jumpCandidates.firstOrNull { it.id == jumpHostId }?.let { "${it.label}  (${it.displayAddress})" } ?: "Direct connection",
                    onValueChange = {}, readOnly = true, label = { Text("Route") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(jumpMenu) },
                    supportingText = {
                        Text("Like ssh -J: SSHnell logs in to the jump host first, then opens a tunnel from there to this host. The host name above is resolved by the jump host, so private LAN addresses work.")
                    },
                    modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable),
                )
                ExposedDropdownMenu(expanded = jumpMenu, onDismissRequest = { jumpMenu = false }) {
                    DropdownMenuItem(text = { Text("Direct connection") }, onClick = { jumpHostId = null; jumpMenu = false })
                    jumpCandidates.forEach { h ->
                        DropdownMenuItem(text = { Text("${h.label}  ·  ${h.displayAddress}") }, onClick = { jumpHostId = h.id; jumpMenu = false })
                    }
                }
            }

            SectionLabel("Extras", Modifier.padding(start = 0.dp, top = 8.dp))
            OutlinedTextField(
                startup, { startup = it }, label = { Text("Run on connect (optional)") },
                placeholder = { Text("tmux attach || tmux") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            )
            Text("Colour", style = MaterialTheme.typography.labelLarge, color = Brand.Muted)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Brand.hostColors.forEachIndexed { i, c -> ColorDot(c, selected = i == colorIndex) { colorIndex = i } }
            }
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = ::save, enabled = valid, modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Brand.Mint, contentColor = Brand.Ink),
            ) { Text("Save host") }
            Spacer(Modifier.height(32.dp))
        }
    }
}

@Composable
private fun ColorDot(color: Color, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(30.dp)
            .clip(CircleShape)
            .background(color)
            .border(if (selected) 3.dp else 0.dp, if (selected) Color.White else Color.Transparent, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) Icon(Icons.Filled.Check, null, tint = Brand.Ink, modifier = Modifier.size(16.dp))
    }
}
