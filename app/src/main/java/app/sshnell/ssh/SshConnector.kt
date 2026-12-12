package app.sshnell.ssh

import app.sshnell.data.AuthType
import app.sshnell.data.Host
import app.sshnell.data.KnownHost
import app.sshnell.data.Repository
import net.schmizz.sshj.AndroidConfig
import net.schmizz.sshj.SSHClient
import net.schmizz.sshj.common.KeyType
import net.schmizz.sshj.transport.verification.HostKeyVerifier
import net.schmizz.sshj.userauth.method.AuthKeyboardInteractive
import net.schmizz.sshj.userauth.method.AuthMethod
import net.schmizz.sshj.userauth.method.AuthPassword
import net.schmizz.sshj.userauth.method.AuthPublickey
import net.schmizz.sshj.userauth.method.PasswordResponseProvider
import net.schmizz.sshj.userauth.password.PasswordFinder
import net.schmizz.sshj.userauth.password.Resource
import java.security.PublicKey
import java.util.concurrent.TimeUnit

/** What the user is asked when a server's host key is new or has changed. */
data class HostKeyQuestion(
    val hostPort: String,
    val keyType: String,
    val fingerprint: String,
    val previousFingerprint: String?,
)

/** Blocking callback (called on an SSH transport thread) that returns true if the user trusts the key. */
fun interface HostKeyPrompter {
    fun ask(question: HostKeyQuestion): Boolean
}

class SshConnectException(message: String, cause: Throwable? = null) : Exception(message, cause)

object SshConnector {

    /**
     * Connects and authenticates. [prompter] is consulted for unknown or changed host keys;
     * pass null for background work (widgets), which then only accepts already-trusted hosts.
     */
    fun connect(repo: Repository, host: Host, prompter: HostKeyPrompter?, overridePassword: String? = null): SSHClient {
        val client = SSHClient(AndroidConfig())
        client.connectTimeout = 15_000
        client.timeout = 0
        client.addHostKeyVerifier(TofuVerifier(repo, prompter))
        try {
            client.connect(host.hostname, host.port)
        } catch (e: Exception) {
            runCatching { client.close() }
            val msg = e.message ?: e.javaClass.simpleName
            throw SshConnectException(
                if (msg.contains("HostKey", ignoreCase = true) || msg.contains("verify", ignoreCase = true))
                    "Host key was not trusted." else "Could not reach ${host.hostname}:${host.port} ($msg)", e
            )
        }
        client.connection.keepAlive.keepAliveInterval = 30
        try {
            client.auth(host.username, authMethods(repo, host, overridePassword))
        } catch (e: Exception) {
            runCatching { client.disconnect() }
            throw SshConnectException("Authentication failed for ${host.username}. ${e.message ?: ""}".trim(), e)
        }
        return client
    }

    private fun authMethods(repo: Repository, host: Host, overridePassword: String?): List<AuthMethod> {
        val methods = mutableListOf<AuthMethod>()
        if (host.authType == AuthType.KEY) {
            val key = repo.key(host.keyId) ?: throw SshConnectException("The key for this host was deleted. Edit the host to pick a key.")
            methods += AuthPublickey(KeyTools.loadProvider(key.privateKey, key.passphrase))
        }
        val password = overridePassword ?: host.password
        if (!password.isNullOrEmpty()) {
            val finder = object : PasswordFinder {
                override fun reqPassword(resource: Resource<*>?): CharArray = password.toCharArray()
                override fun shouldRetry(resource: Resource<*>?): Boolean = false
            }
            methods += AuthPassword(finder)
            methods += AuthKeyboardInteractive(PasswordResponseProvider(finder))
        }
        if (methods.isEmpty()) throw SshConnectException("No password or key set for this host.")
        return methods
    }

    /** Runs a single command over an exec channel and returns stdout (stderr appended on failure). */
    fun exec(client: SSHClient, command: String, timeoutSeconds: Long = 20): ExecResult {
        client.startSession().use { session ->
            val cmd = session.exec(command)
            val out = cmd.inputStream.readBytes().decodeToString()
            val err = cmd.errorStream.readBytes().decodeToString()
            cmd.join(timeoutSeconds, TimeUnit.SECONDS)
            return ExecResult(out, err, cmd.exitStatus)
        }
    }

    /** Connects, runs [command], disconnects. Background-safe (no host key prompts). */
    fun runOnce(repo: Repository, host: Host, command: String): ExecResult {
        val client = connect(repo, host, prompter = null)
        try {
            return exec(client, command)
        } finally {
            runCatching { client.disconnect() }
        }
    }
}

data class ExecResult(val stdout: String, val stderr: String, val exitStatus: Int?) {
    val combined: String get() = if (stderr.isBlank()) stdout else (stdout + (if (stdout.isEmpty()) "" else "\n") + stderr)
}

/** Trust-on-first-use host key verification backed by the encrypted vault. */
private class TofuVerifier(private val repo: Repository, private val prompter: HostKeyPrompter?) : HostKeyVerifier {

    override fun verify(hostname: String, port: Int, key: PublicKey): Boolean {
        val hostPort = "$hostname:$port"
        val type = KeyType.fromKey(key).toString()
        val fp = KeyTools.fingerprint(key)
        val known = repo.knownHost(hostPort)
        if (known != null && known.fingerprint == fp) return true
        val p = prompter ?: return false
        val ok = p.ask(HostKeyQuestion(hostPort, type, fp, known?.fingerprint))
        if (ok) repo.trustHost(KnownHost(hostPort, type, fp))
        return ok
    }

    override fun findExistingAlgorithms(hostname: String, port: Int): List<String> =
        repo.knownHost("$hostname:$port")?.let { listOf(it.keyType) } ?: emptyList()
}
