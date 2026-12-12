package app.sshnell

import app.sshnell.data.HistoryEntry
import app.sshnell.ssh.KeyAlgorithm
import app.sshnell.ssh.KeyTools
import app.sshnell.ssh.StatsProbe
import app.sshnell.terminal.Autocomplete
import org.bouncycastle.jce.provider.BouncyCastleProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test
import java.security.Security

class CoreLogicTest {
    companion object {
        @JvmStatic @BeforeClass fun setup() {
            Security.removeProvider("BC")
            Security.addProvider(BouncyCastleProvider())
        }
    }

    @Test fun generatedKeysRoundTripThroughSshj() {
        for (alg in KeyAlgorithm.values()) {
            val gen = KeyTools.generate(alg, "test@sshnell")
            val again = KeyTools.inspect(gen.privateKey, null, "test@sshnell")
            assertEquals(alg.name, gen.publicKey, again.publicKey)
            assertEquals(gen.fingerprint, again.fingerprint)
            assertTrue(gen.fingerprint.startsWith("SHA256:"))
        }
    }

    @Test fun parsesStats() {
        val out = """
            ##CPU
            cpu  100 0 100 800 0 0 0 0 0 0
            cpu  150 0 150 900 0 0 0 0 0 0
            ##LOAD
            0.52 0.40 0.30 1/234 5678
            ##MEM
            MemTotal:       16000000 kB
            MemAvailable:    8000000 kB
            SwapTotal:       2000000 kB
            SwapFree:        1000000 kB
            ##DISK
            /dev/sda1 100000 25000 75000 25% /
            ##UPTIME
            93784.12 100.0
            ##HOST
            box
            ##NCPU
            4
            ##PROCS
              123  55.0  1.2 java
              456   3.1  0.4 sshd
        """.trimIndent()
        val s = StatsProbe.parse(out)
        assertEquals(50f, s.cpuPercent, 0.01f)
        assertEquals(0.52f, s.load1, 0.001f)
        assertEquals(50f, s.memPercent, 0.01f)
        assertEquals(25f, s.diskPercent, 0.01f)
        assertEquals(93784L, s.uptimeSeconds)
        assertEquals("box", s.hostname)
        assertEquals(4, s.cores)
        assertEquals(2, s.processes.size)
        assertEquals("java", s.processes[0].command)
    }

    @Test fun autocompletePrefersHostHistory() {
        var h = emptyList<HistoryEntry>()
        h = Autocomplete.record(h, "git status", "a")
        h = Autocomplete.record(h, "git stash", "b")
        val s = Autocomplete.suggest("git st", "a", h, emptyList())
        assertEquals("git status", s.first().text)
        assertTrue(s.any { it.text == "git stash" })
    }
}
