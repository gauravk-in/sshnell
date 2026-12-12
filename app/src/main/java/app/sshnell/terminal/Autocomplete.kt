package app.sshnell.terminal

import app.sshnell.data.HistoryEntry
import app.sshnell.data.Snippet
import kotlin.math.ln

enum class SuggestionKind { HISTORY, SNIPPET, COMMAND }

data class Suggestion(val text: String, val kind: SuggestionKind, val label: String = text)

/**
 * Ranks completions for the command being typed, from (in order of weight) this host's history,
 * global history, saved snippets and a built-in dictionary of common shell commands.
 */
object Autocomplete {

    private val commands = listOf(
        "ls -lah", "cd ..", "cd ~", "pwd", "cat ", "less ", "tail -f ", "tail -n 100 ", "head -n 20 ",
        "grep -rn ", "find . -name ", "du -sh *", "df -h", "free -h", "top", "htop", "uptime", "whoami",
        "sudo ", "sudo !!", "clear", "exit", "history | grep ", "ps aux | grep ", "kill -9 ", "chmod +x ",
        "mkdir -p ", "rm -rf ", "cp -r ", "mv ", "nano ", "vim ", "watch -n 1 ", "journalctl -fu ",
        "journalctl -xe", "ip a", "ss -tulpn", "ping -c 4 ", "curl -I ", "wget ", "tar -xzf ", "tar -czf ",
        "ssh-keygen -t ed25519", "tmux attach || tmux", "tmux ls", "screen -r",
    )

    private val subcommands = mapOf(
        "git" to listOf("status", "pull", "push", "log --oneline -n 20", "diff", "add -A", "commit -m \"", "checkout ", "switch ", "branch -a", "stash", "fetch --all"),
        "docker" to listOf("ps", "ps -a", "logs -f ", "exec -it ", "compose up -d", "compose down", "compose logs -f", "images", "stats", "restart "),
        "systemctl" to listOf("status ", "restart ", "start ", "stop ", "enable --now ", "--failed", "list-units --type=service"),
        "kubectl" to listOf("get pods", "get pods -A", "logs -f ", "describe pod ", "get svc", "get nodes", "apply -f "),
        "apt" to listOf("update", "upgrade", "install ", "search ", "remove "),
        "sudo" to listOf("apt update && sudo apt upgrade", "systemctl restart ", "reboot", "-i", "journalctl -fu "),
        "tmux" to listOf("attach", "ls", "new -s ", "kill-session -t "),
    )

    fun suggest(
        input: String,
        hostId: String?,
        history: List<HistoryEntry>,
        snippets: List<Snippet>,
        limit: Int = 12,
    ): List<Suggestion> {
        val now = System.currentTimeMillis()
        val out = LinkedHashMap<String, Suggestion>()
        fun add(s: Suggestion) { if (s.text != input && s.text.isNotBlank() && s.text !in out) out[s.text] = s }

        val scoredHistory = history.asSequence()
            .filter { input.isEmpty() || it.command.startsWith(input) || (input.length >= 3 && it.command.contains(input)) }
            .map { e ->
                val ageHours = (now - e.lastUsed) / 3_600_000.0
                var score = ln(1.0 + e.count) * 2 - ln(1.0 + ageHours) * 0.5
                if (e.hostId != null && e.hostId == hostId) score += 3
                if (e.command.startsWith(input)) score += 2
                e to score
            }
            .sortedByDescending { it.second }
            .map { it.first }
            .take(if (input.isEmpty()) 8 else limit)
        scoredHistory.forEach { add(Suggestion(it.command, SuggestionKind.HISTORY)) }

        if (input.isNotEmpty()) {
            snippets.filter { it.command.startsWith(input) || it.name.contains(input, ignoreCase = true) }
                .forEach { add(Suggestion(it.command, SuggestionKind.SNIPPET, it.name)) }

            val firstWord = input.substringBefore(' ')
            if (input.contains(' ')) {
                val rest = input.substringAfter(' ')
                subcommands[firstWord]?.filter { it.startsWith(rest) }
                    ?.forEach { add(Suggestion("$firstWord $it", SuggestionKind.COMMAND)) }
            } else {
                subcommands.keys.filter { it.startsWith(input) }.forEach { add(Suggestion("$it ", SuggestionKind.COMMAND)) }
            }
            commands.filter { it.startsWith(input) }.forEach { add(Suggestion(it, SuggestionKind.COMMAND)) }
        } else {
            snippets.take(4).forEach { add(Suggestion(it.command, SuggestionKind.SNIPPET, it.name)) }
        }
        return out.values.take(limit)
    }

    /** Adds a command to history, bumping count/recency, and caps the list. */
    fun record(history: List<HistoryEntry>, command: String, hostId: String?, cap: Int = 600): List<HistoryEntry> {
        val cmd = command.trim()
        if (cmd.isEmpty() || cmd.length > 500) return history
        val idx = history.indexOfFirst { it.command == cmd && it.hostId == hostId }
        val updated = if (idx >= 0) {
            val e = history[idx]
            history.toMutableList().apply { this[idx] = e.copy(count = e.count + 1, lastUsed = System.currentTimeMillis()) }
        } else {
            history + HistoryEntry(cmd, hostId)
        }
        return if (updated.size > cap) updated.sortedByDescending { it.lastUsed }.take(cap) else updated
    }
}
