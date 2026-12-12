package app.sshnell.ssh

import kotlinx.serialization.Serializable

@Serializable
data class ProcInfo(val pid: Int, val cpu: Float, val mem: Float, val command: String)

@Serializable
data class ServerStats(
    val hostname: String = "",
    val cpuPercent: Float = 0f,
    val cores: Int = 1,
    val load1: Float = 0f,
    val load5: Float = 0f,
    val load15: Float = 0f,
    val memTotalKb: Long = 0,
    val memAvailableKb: Long = 0,
    val swapTotalKb: Long = 0,
    val swapFreeKb: Long = 0,
    val diskTotalKb: Long = 0,
    val diskUsedKb: Long = 0,
    val uptimeSeconds: Long = 0,
    val processes: List<ProcInfo> = emptyList(),
    val fetchedAt: Long = System.currentTimeMillis(),
) {
    val memUsedKb: Long get() = (memTotalKb - memAvailableKb).coerceAtLeast(0)
    val memPercent: Float get() = if (memTotalKb > 0) memUsedKb * 100f / memTotalKb else 0f
    val swapPercent: Float get() = if (swapTotalKb > 0) (swapTotalKb - swapFreeKb) * 100f / swapTotalKb else 0f
    val diskPercent: Float get() = if (diskTotalKb > 0) diskUsedKb * 100f / diskTotalKb else 0f
}

/** Collects a one-shot, htop-style snapshot over an exec channel (Linux hosts). */
object StatsProbe {
    const val COMMAND = "LC_ALL=C; export LC_ALL; " +
        "echo '##CPU'; head -n1 /proc/stat; sleep 0.5; head -n1 /proc/stat; " +
        "echo '##LOAD'; cat /proc/loadavg; " +
        "echo '##MEM'; grep -E '^(MemTotal|MemAvailable|SwapTotal|SwapFree):' /proc/meminfo; " +
        "echo '##DISK'; df -Pk / | tail -n1; " +
        "echo '##UPTIME'; cat /proc/uptime; " +
        "echo '##HOST'; hostname; " +
        "echo '##NCPU'; (nproc 2>/dev/null || grep -c ^processor /proc/cpuinfo); " +
        "echo '##PROCS'; (ps -eo pid=,pcpu=,pmem=,comm= --sort=-pcpu 2>/dev/null | head -n 8)"

    fun parse(output: String): ServerStats {
        val sections = mutableMapOf<String, MutableList<String>>()
        var current = ""
        for (raw in output.lines()) {
            val line = raw.trim()
            if (line.startsWith("##")) {
                current = line.removePrefix("##")
                sections[current] = mutableListOf()
            } else if (line.isNotEmpty() && current.isNotEmpty()) {
                sections[current]?.add(line)
            }
        }
        var stats = ServerStats()

        sections["CPU"]?.let { lines ->
            if (lines.size >= 2) {
                val a = cpuTimes(lines[0]); val b = cpuTimes(lines[1])
                if (a != null && b != null) {
                    val total = (b.first - a.first).toFloat()
                    val idle = (b.second - a.second).toFloat()
                    if (total > 0) stats = stats.copy(cpuPercent = ((total - idle) / total * 100f).coerceIn(0f, 100f))
                }
            }
        }
        sections["LOAD"]?.firstOrNull()?.split(Regex("\\s+"))?.let { p ->
            stats = stats.copy(
                load1 = p.getOrNull(0)?.toFloatOrNull() ?: 0f,
                load5 = p.getOrNull(1)?.toFloatOrNull() ?: 0f,
                load15 = p.getOrNull(2)?.toFloatOrNull() ?: 0f,
            )
        }
        sections["MEM"]?.forEach { l ->
            val parts = l.split(Regex("[:\\s]+"))
            val v = parts.getOrNull(1)?.toLongOrNull() ?: return@forEach
            stats = when (parts[0]) {
                "MemTotal" -> stats.copy(memTotalKb = v)
                "MemAvailable" -> stats.copy(memAvailableKb = v)
                "SwapTotal" -> stats.copy(swapTotalKb = v)
                "SwapFree" -> stats.copy(swapFreeKb = v)
                else -> stats
            }
        }
        sections["DISK"]?.firstOrNull()?.split(Regex("\\s+"))?.let { p ->
            stats = stats.copy(
                diskTotalKb = p.getOrNull(1)?.toLongOrNull() ?: 0,
                diskUsedKb = p.getOrNull(2)?.toLongOrNull() ?: 0,
            )
        }
        sections["UPTIME"]?.firstOrNull()?.split(" ")?.firstOrNull()?.toDoubleOrNull()?.let {
            stats = stats.copy(uptimeSeconds = it.toLong())
        }
        sections["HOST"]?.firstOrNull()?.let { stats = stats.copy(hostname = it) }
        sections["NCPU"]?.firstOrNull()?.toIntOrNull()?.let { stats = stats.copy(cores = it.coerceAtLeast(1)) }
        sections["PROCS"]?.let { lines ->
            val procs = lines.mapNotNull { l ->
                val p = l.split(Regex("\\s+"), limit = 4)
                if (p.size < 4) null
                else ProcInfo(
                    pid = p[0].toIntOrNull() ?: return@mapNotNull null,
                    cpu = p[1].toFloatOrNull() ?: 0f,
                    mem = p[2].toFloatOrNull() ?: 0f,
                    command = p[3],
                )
            }
            stats = stats.copy(processes = procs)
        }
        return stats
    }

    /** Returns (total, idle) jiffies from a /proc/stat "cpu" line. */
    private fun cpuTimes(line: String): Pair<Long, Long>? {
        val p = line.split(Regex("\\s+"))
        if (p.firstOrNull() != "cpu") return null
        val nums = p.drop(1).mapNotNull { it.toLongOrNull() }
        if (nums.size < 4) return null
        val idle = nums[3] + (nums.getOrNull(4) ?: 0)
        return nums.sum() to idle
    }
}

fun formatKb(kb: Long): String {
    val units = listOf("K", "M", "G", "T")
    var v = kb.toDouble()
    var i = 0
    while (v >= 1024 && i < units.lastIndex) { v /= 1024; i++ }
    return if (v >= 100 || i == 0) "%.0f%s".format(v, units[i]) else "%.1f%s".format(v, units[i])
}

fun formatUptime(seconds: Long): String {
    val d = seconds / 86400; val h = (seconds % 86400) / 3600; val m = (seconds % 3600) / 60
    return when {
        d > 0 -> "${d}d ${h}h"
        h > 0 -> "${h}h ${m}m"
        else -> "${m}m"
    }
}
