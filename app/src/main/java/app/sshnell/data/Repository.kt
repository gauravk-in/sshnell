package app.sshnell.data

import android.content.Context
import android.util.Log
import app.sshnell.terminal.Autocomplete
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import java.io.File

/** Single source of truth for hosts, keys, snippets, history and settings. Persisted encrypted. */
class Repository private constructor(context: Context) {

    private val vault = Vault(File(context.filesDir, "vault.bin"))
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val _data = MutableStateFlow(load())
    val data: StateFlow<VaultData> = _data.asStateFlow()
    private var pendingSave: Job? = null

    private fun load(): VaultData = try {
        vault.read()?.let { json.decodeFromString(VaultData.serializer(), it.decodeToString()) } ?: VaultData()
    } catch (e: Exception) {
        Log.e(TAG, "Could not read vault", e)
        VaultData()
    }

    private fun mutate(immediate: Boolean = true, block: (VaultData) -> VaultData) {
        _data.update(block)
        pendingSave?.cancel()
        pendingSave = scope.launch {
            if (!immediate) delay(1500)
            try {
                vault.write(json.encodeToString(VaultData.serializer(), _data.value).encodeToByteArray())
            } catch (e: Exception) {
                Log.e(TAG, "Could not save vault", e)
            }
        }
    }

    fun host(id: String?): Host? = id?.let { i -> data.value.hosts.firstOrNull { it.id == i } }
    fun key(id: String?): SshKey? = id?.let { i -> data.value.keys.firstOrNull { it.id == i } }

    fun upsertHost(host: Host) = mutate { d ->
        val exists = d.hosts.any { it.id == host.id }
        d.copy(hosts = if (exists) d.hosts.map { if (it.id == host.id) host else it } else d.hosts + host)
    }

    fun deleteHost(id: String) = mutate { d ->
        d.copy(hosts = d.hosts.filterNot { it.id == id }.map { if (it.jumpHostId == id) it.copy(jumpHostId = null) else it })
    }

    /** The chain of jump hosts for [host], nearest first (A via B via C -> [B, C]). Stops on cycles. */
    fun jumpChain(host: Host): List<Host> {
        val chain = mutableListOf<Host>()
        var next = host(host.jumpHostId)
        while (next != null && next.id != host.id && chain.none { it.id == next!!.id } && chain.size < 5) {
            chain += next
            next = host(next.jumpHostId)
        }
        return chain
    }

    fun touchHost(id: String) = mutate { d ->
        d.copy(hosts = d.hosts.map { if (it.id == id) it.copy(lastConnected = System.currentTimeMillis()) else it })
    }

    fun upsertKey(key: SshKey) = mutate { d ->
        val exists = d.keys.any { it.id == key.id }
        d.copy(keys = if (exists) d.keys.map { if (it.id == key.id) key else it } else d.keys + key)
    }

    fun deleteKey(id: String) = mutate { d ->
        d.copy(
            keys = d.keys.filterNot { it.id == id },
            hosts = d.hosts.map { if (it.keyId == id) it.copy(keyId = null) else it },
        )
    }

    fun upsertSnippet(s: Snippet) = mutate { d ->
        val exists = d.snippets.any { it.id == s.id }
        d.copy(snippets = if (exists) d.snippets.map { if (it.id == s.id) s else it } else d.snippets + s)
    }

    fun deleteSnippet(id: String) = mutate { d -> d.copy(snippets = d.snippets.filterNot { it.id == id }) }

    fun knownHost(hostPort: String): KnownHost? = data.value.knownHosts[hostPort]

    fun trustHost(k: KnownHost) = mutate { d -> d.copy(knownHosts = d.knownHosts + (k.hostPort to k)) }

    fun recordCommand(command: String, hostId: String?) = mutate(immediate = false) { d ->
        d.copy(history = Autocomplete.record(d.history, command, hostId))
    }

    fun deleteHistory(command: String) = mutate { d -> d.copy(history = d.history.filterNot { it.command == command }) }

    fun clearHistory() = mutate { d -> d.copy(history = emptyList()) }

    fun updateSettings(block: (AppSettings) -> AppSettings) = mutate { d -> d.copy(settings = block(d.settings)) }

    fun pinCommand(command: String) = updateSettings { st ->
        val c = command.trim()
        if (c.isEmpty() || c in st.pinnedCommands) st else st.copy(pinnedCommands = st.pinnedCommands + c)
    }

    fun unpinCommand(command: String) = updateSettings { st -> st.copy(pinnedCommands = st.pinnedCommands - command) }

    fun movePinned(command: String, delta: Int) = updateSettings { st ->
        val list = st.pinnedCommands.toMutableList()
        val i = list.indexOf(command)
        val j = i + delta
        if (i < 0 || j !in list.indices) st else st.copy(pinnedCommands = list.apply { add(j, removeAt(i)) })
    }

    companion object {
        private const val TAG = "SSHnellRepo"
        @Volatile private var instance: Repository? = null
        fun get(context: Context): Repository =
            instance ?: synchronized(this) { instance ?: Repository(context.applicationContext).also { instance = it } }
    }
}
