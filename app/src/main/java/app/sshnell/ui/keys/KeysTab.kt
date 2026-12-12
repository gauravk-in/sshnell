package app.sshnell.ui.keys

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sshnell.data.Host
import app.sshnell.data.Repository
import app.sshnell.data.SshKey
import app.sshnell.ssh.KeyAlgorithm
import app.sshnell.ssh.KeyTools
import app.sshnell.ssh.SshConnector
import app.sshnell.ui.EmptyState
import app.sshnell.ui.LetterAvatar
import app.sshnell.ui.theme.Brand
import app.sshnell.ui.theme.MonoFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun KeysTab(repo: Repository, keys: List<SshKey>, hosts: List<Host>, snackbar: SnackbarHostState) {
    var fabMenu by remember { mutableStateOf(false) }
    var showGenerate by remember { mutableStateOf(false) }
    var showImport by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<SshKey?>(null) }

    Box(Modifier.fillMaxSize()) {
        if (keys.isEmpty()) {
            EmptyState(
                Icons.Outlined.Key, "No SSH keys yet",
                "Generate a new Ed25519 key in one tap, or import an existing private key. Keys are encrypted on this device.",
                Modifier.align(Alignment.Center),
            )
        } else {
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(keys, key = { it.id }) { k ->
                    val usedBy = hosts.count { it.keyId == k.id }
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Brand.Surface)
                            .clickable { selected = k }.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        LetterAvatar(k.name, Brand.Sky)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(k.name, style = MaterialTheme.typography.titleMedium)
                            Text(k.type + if (usedBy > 0) "  ·  used by $usedBy host${if (usedBy > 1) "s" else ""}" else "",
                                style = MaterialTheme.typography.bodySmall, color = Brand.Muted)
                            Text(k.fingerprint, fontFamily = MonoFamily, fontSize = 11.sp, color = Brand.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
        Box(Modifier.align(Alignment.BottomEnd).padding(20.dp)) {
            ExtendedFloatingActionButton(
                onClick = { fabMenu = true }, icon = { Icon(Icons.Filled.Add, null) }, text = { Text("Add key") },
                containerColor = Brand.Mint, contentColor = Brand.Ink,
            )
            DropdownMenu(expanded = fabMenu, onDismissRequest = { fabMenu = false }) {
                DropdownMenuItem(text = { Text("Generate new key") }, leadingIcon = { Icon(Icons.Outlined.AutoAwesome, null) }, onClick = { fabMenu = false; showGenerate = true })
                DropdownMenuItem(text = { Text("Import private key") }, leadingIcon = { Icon(Icons.Outlined.FileOpen, null) }, onClick = { fabMenu = false; showImport = true })
            }
        }
    }

    if (showGenerate) GenerateKeyDialog(repo, onDismiss = { showGenerate = false })
    if (showImport) ImportKeyDialog(repo, onDismiss = { showImport = false })
    selected?.let { k -> KeySheet(repo, k, hosts, snackbar, onDismiss = { selected = null }) }
}

@Composable
private fun GenerateKeyDialog(repo: Repository, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf("sshnell-${android.os.Build.MODEL.lowercase().replace(' ', '-')}") }
    var alg by remember { mutableStateOf(KeyAlgorithm.ED25519) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Generate key") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Name / comment") }, singleLine = true)
                KeyAlgorithm.entries.forEach { a ->
                    Row(
                        Modifier.fillMaxWidth().selectable(selected = alg == a, onClick = { alg = a }),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = alg == a, onClick = { alg = a })
                        Text(a.label)
                    }
                }
                if (busy) Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp)); Text("Generating…")
                }
                error?.let { Text(it, color = Brand.Coral) }
            }
        },
        confirmButton = {
            TextButton(enabled = !busy && name.isNotBlank(), onClick = {
                busy = true
                scope.launch {
                    try {
                        val m = withContext(Dispatchers.Default) { KeyTools.generate(alg, name.trim()) }
                        repo.upsertKey(SshKey(name = name.trim(), type = m.type, privateKey = m.privateKey, publicKey = m.publicKey, fingerprint = m.fingerprint))
                        onDismiss()
                    } catch (e: Exception) {
                        error = e.message ?: "Key generation failed"
                        busy = false
                    }
                }
            }) { Text("Generate") }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun ImportKeyDialog(repo: Repository, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var name by remember { mutableStateOf("") }
    var pem by remember { mutableStateOf("") }
    var passphrase by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes() }?.let { bytes ->
                    if (bytes.size > 64 * 1024) error("File is too large to be a private key")
                    pem = bytes.decodeToString()
                }
                if (name.isBlank()) name = uri.lastPathSegment?.substringAfterLast('/')?.substringAfterLast(':') ?: "imported"
            }.onFailure { error = it.message }
        }
    }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Import private key") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true)
                OutlinedButton(onClick = { picker.launch(arrayOf("*/*")) }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Outlined.FileOpen, null); Spacer(Modifier.width(8.dp)); Text("Choose file")
                }
                OutlinedTextField(
                    pem, { pem = it }, label = { Text("…or paste key") },
                    placeholder = { Text("-----BEGIN OPENSSH PRIVATE KEY-----") },
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFamily),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 100.dp, max = 200.dp),
                )
                OutlinedTextField(
                    passphrase, { passphrase = it }, label = { Text("Passphrase (if encrypted)") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                )
                error?.let { Text(it, color = Brand.Coral) }
            }
        },
        confirmButton = {
            TextButton(enabled = !busy && pem.isNotBlank(), onClick = {
                busy = true; error = null
                scope.launch {
                    try {
                        val label = name.ifBlank { "imported key" }
                        val m = withContext(Dispatchers.Default) { KeyTools.inspect(pem, passphrase.ifEmpty { null }, label) }
                        repo.upsertKey(SshKey(name = label, type = m.type, privateKey = m.privateKey, publicKey = m.publicKey, fingerprint = m.fingerprint, passphrase = passphrase.ifEmpty { null }))
                        onDismiss()
                    } catch (e: Exception) {
                        error = e.message ?: "Could not read this key"
                        busy = false
                    }
                }
            }) { Text("Import") }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("Cancel") } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun KeySheet(repo: Repository, key: SshKey, hosts: List<Host>, snackbar: SnackbarHostState, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var confirmDelete by remember { mutableStateOf(false) }
    var installMenu by remember { mutableStateOf(false) }
    var installing by remember { mutableStateOf(false) }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Brand.Surface) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(key.name, style = MaterialTheme.typography.titleLarge)
            Text("${key.type}  ·  ${key.fingerprint}", fontFamily = MonoFamily, fontSize = 11.sp, color = Brand.Muted)
            Text("Public key", style = MaterialTheme.typography.labelLarge, color = Brand.Muted)
            Text(
                key.publicKey, fontFamily = MonoFamily, fontSize = 11.sp, maxLines = 4, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Brand.Ink).padding(12.dp),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = {
                    copy(context, key.publicKey)
                    scope.launch { snackbar.showSnackbar("Public key copied") }
                }) { Icon(Icons.Outlined.ContentCopy, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Copy") }
                FilledTonalButton(onClick = {
                    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, key.publicKey)
                    context.startActivity(Intent.createChooser(send, "Share public key"))
                }) { Icon(Icons.Outlined.Share, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Share") }
            }
            Box {
                OutlinedButton(onClick = { installMenu = true }, enabled = !installing && hosts.isNotEmpty(), modifier = Modifier.fillMaxWidth()) {
                    if (installing) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    else Icon(Icons.Outlined.Upload, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp)); Text("Install on a host (authorized_keys)")
                }
                DropdownMenu(expanded = installMenu, onDismissRequest = { installMenu = false }) {
                    hosts.forEach { h ->
                        DropdownMenuItem(text = { Text("${h.label}  (${h.displayAddress})") }, onClick = {
                            installMenu = false; installing = true
                            scope.launch {
                                val msg = withContext(Dispatchers.IO) {
                                    runCatching {
                                        val q = key.publicKey.replace("'", "'\\''")
                                        val cmd = "umask 077; mkdir -p ~/.ssh && touch ~/.ssh/authorized_keys && " +
                                            "(grep -qxF '$q' ~/.ssh/authorized_keys || echo '$q' >> ~/.ssh/authorized_keys) && echo OK"
                                        val r = SshConnector.runOnce(repo, h, cmd)
                                        if (r.stdout.contains("OK")) "Key installed on ${h.label}" else "Install failed: ${r.combined.take(200)}"
                                    }.getOrElse { e ->
                                        if (e.message?.contains("not trusted") == true) "Connect to ${h.label} once first to trust its host key."
                                        else "Install failed: ${e.message}"
                                    }
                                }
                                installing = false
                                snackbar.showSnackbar(msg)
                            }
                        })
                    }
                }
            }
            TextButton(onClick = { confirmDelete = true }) {
                Icon(Icons.Outlined.Delete, null, tint = Brand.Coral); Spacer(Modifier.width(6.dp)); Text("Delete key", color = Brand.Coral)
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete ${key.name}?") },
            text = { Text("The private key is erased from this device and can't be recovered. Hosts using it will need another key or a password.") },
            confirmButton = { TextButton(onClick = { repo.deleteKey(key.id); confirmDelete = false; onDismiss() }) { Text("Delete", color = Brand.Coral) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

private fun copy(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("SSHnell", text))
}
