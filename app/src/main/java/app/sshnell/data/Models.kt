package app.sshnell.data

import kotlinx.serialization.Serializable
import java.util.UUID

fun newId(): String = UUID.randomUUID().toString()

@Serializable
enum class AuthType { PASSWORD, KEY }

@Serializable
data class Host(
    val id: String = newId(),
    val label: String,
    val hostname: String,
    val port: Int = 22,
    val username: String,
    val authType: AuthType = AuthType.PASSWORD,
    val password: String? = null,
    val keyId: String? = null,
    val colorIndex: Int = 0,
    val startupCommand: String? = null,
    val lastConnected: Long = 0,
    /** Optional jump host (ProxyJump): connect to this host through another saved host. */
    val jumpHostId: String? = null,
) {
    val displayAddress: String get() = if (port == 22) "$username@$hostname" else "$username@$hostname:$port"
}

@Serializable
data class SshKey(
    val id: String = newId(),
    val name: String,
    val type: String,
    val privateKey: String,
    val publicKey: String,
    val fingerprint: String,
    val passphrase: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
)

@Serializable
data class Snippet(
    val id: String = newId(),
    val name: String,
    val command: String,
)

@Serializable
data class KnownHost(
    val hostPort: String,
    val keyType: String,
    val fingerprint: String,
)

@Serializable
data class HistoryEntry(
    val command: String,
    val hostId: String? = null,
    val count: Int = 1,
    val lastUsed: Long = System.currentTimeMillis(),
)

@Serializable
data class AppSettings(
    val fontSizeSp: Int = 13,
    val keepScreenOn: Boolean = true,
    val composerByDefault: Boolean = false,
    val showKeysBar: Boolean = true,
    val showCommandBar: Boolean = true,
    val pinnedCommands: List<String> = defaultPinnedCommands(),
    /** "system" follows the phone's dark/light setting; otherwise a palette id from ui/theme/Palettes.kt. */
    val themeId: String = "system",
)

fun defaultPinnedCommands(): List<String> = listOf(
    "ls -lah", "cd ..", "git status", "df -h", "htop", "docker ps", "sudo !!", "clear",
)

@Serializable
data class VaultData(
    val hosts: List<Host> = emptyList(),
    val keys: List<SshKey> = emptyList(),
    val snippets: List<Snippet> = defaultSnippets(),
    val knownHosts: Map<String, KnownHost> = emptyMap(),
    val history: List<HistoryEntry> = emptyList(),
    val settings: AppSettings = AppSettings(),
)

fun defaultSnippets(): List<Snippet> = listOf(
    Snippet(name = "Disk usage", command = "df -h"),
    Snippet(name = "Memory", command = "free -h"),
    Snippet(name = "Top processes", command = "ps aux --sort=-%cpu | head -n 15"),
    Snippet(name = "System uptime", command = "uptime"),
    Snippet(name = "Docker containers", command = "docker ps --format 'table {{.Names}}\\t{{.Status}}'"),
    Snippet(name = "Failed services", command = "systemctl --failed"),
)
