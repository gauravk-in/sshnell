package app.sshnell.ssh

import net.schmizz.sshj.SSHClient
import net.schmizz.sshj.common.Buffer
import net.schmizz.sshj.common.KeyType
import net.schmizz.sshj.userauth.keyprovider.KeyProvider
import net.schmizz.sshj.userauth.password.PasswordFinder
import net.schmizz.sshj.userauth.password.Resource
import org.bouncycastle.crypto.generators.Ed25519KeyPairGenerator
import org.bouncycastle.crypto.params.AsymmetricKeyParameter
import org.bouncycastle.crypto.params.Ed25519KeyGenerationParameters
import org.bouncycastle.crypto.util.OpenSSHPrivateKeyUtil
import org.bouncycastle.crypto.util.OpenSSHPublicKeyUtil
import org.bouncycastle.crypto.util.PrivateKeyFactory
import org.bouncycastle.crypto.util.PublicKeyFactory
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.PublicKey
import java.security.SecureRandom
import java.security.spec.ECGenParameterSpec
import java.util.Base64

enum class KeyAlgorithm(val label: String) {
    ED25519("Ed25519 (recommended)"),
    ECDSA_P256("ECDSA P-256"),
    RSA_4096("RSA 4096"),
}

/** The result of generating or importing a key. */
data class KeyMaterial(
    val type: String,
    val privateKey: String,
    val publicKey: String,
    val fingerprint: String,
)

object KeyTools {

    fun generate(algorithm: KeyAlgorithm, comment: String): KeyMaterial {
        val random = SecureRandom()
        val (privParams, pubParams, pem) = when (algorithm) {
            KeyAlgorithm.ED25519 -> {
                val gen = Ed25519KeyPairGenerator()
                gen.init(Ed25519KeyGenerationParameters(random))
                val kp = gen.generateKeyPair()
                Triple(kp.private, kp.public, "OPENSSH PRIVATE KEY")
            }
            KeyAlgorithm.ECDSA_P256 -> {
                val kpg = KeyPairGenerator.getInstance("EC")
                kpg.initialize(ECGenParameterSpec("secp256r1"), random)
                val kp = kpg.generateKeyPair()
                Triple(
                    PrivateKeyFactory.createKey(kp.private.encoded),
                    PublicKeyFactory.createKey(kp.public.encoded),
                    "EC PRIVATE KEY"
                )
            }
            KeyAlgorithm.RSA_4096 -> {
                val kpg = KeyPairGenerator.getInstance("RSA")
                kpg.initialize(4096, random)
                val kp = kpg.generateKeyPair()
                Triple(
                    PrivateKeyFactory.createKey(kp.private.encoded),
                    PublicKeyFactory.createKey(kp.public.encoded),
                    "RSA PRIVATE KEY"
                )
            }
        }
        val privateBlob = OpenSSHPrivateKeyUtil.encodePrivateKey(privParams)
        val privatePem = toPem(pem, privateBlob)
        val publicBlob = OpenSSHPublicKeyUtil.encodePublicKey(pubParams as AsymmetricKeyParameter)
        val type = readSshString(publicBlob)
        return KeyMaterial(
            type = type,
            privateKey = privatePem,
            publicKey = "$type ${Base64.getEncoder().encodeToString(publicBlob)} $comment".trim(),
            fingerprint = fingerprint(publicBlob),
        )
    }

    /**
     * Parses an imported private key (OpenSSH, PEM/PKCS#1/PKCS#8 or PuTTY) and derives its public key.
     * Throws with a readable message if the key cannot be read or the passphrase is wrong.
     */
    fun inspect(privateKey: String, passphrase: String?, comment: String): KeyMaterial {
        val provider = loadProvider(privateKey, passphrase)
        val pub: PublicKey = try {
            provider.public
        } catch (e: Exception) {
            throw IllegalArgumentException(
                if (passphrase.isNullOrEmpty()) "Could not read key. If it is encrypted, enter its passphrase."
                else "Could not read key. Check the passphrase.", e
            )
        }
        val blob = Buffer.PlainBuffer().putPublicKey(pub).compactData
        val type = KeyType.fromKey(pub).toString()
        return KeyMaterial(
            type = type,
            privateKey = privateKey.trim() + "\n",
            publicKey = "$type ${Base64.getEncoder().encodeToString(blob)} $comment".trim(),
            fingerprint = fingerprint(blob),
        )
    }

    fun loadProvider(privateKey: String, passphrase: String?): KeyProvider {
        val finder = object : PasswordFinder {
            override fun reqPassword(resource: Resource<*>?): CharArray = (passphrase ?: "").toCharArray()
            override fun shouldRetry(resource: Resource<*>?): Boolean = false
        }
        // SSHClient is only used here as a convenient factory for key-file parsers.
        return SSHClient().loadKeys(privateKey.trim() + "\n", null, finder)
    }

    fun fingerprint(publicBlob: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(publicBlob)
        return "SHA256:" + Base64.getEncoder().withoutPadding().encodeToString(digest)
    }

    fun fingerprint(key: PublicKey): String = fingerprint(Buffer.PlainBuffer().putPublicKey(key).compactData)

    private fun toPem(label: String, der: ByteArray): String {
        val body = Base64.getMimeEncoder(70, "\n".toByteArray()).encodeToString(der)
        return "-----BEGIN $label-----\n$body\n-----END $label-----\n"
    }

    private fun readSshString(blob: ByteArray): String {
        val len = ((blob[0].toInt() and 0xff) shl 24) or ((blob[1].toInt() and 0xff) shl 16) or
            ((blob[2].toInt() and 0xff) shl 8) or (blob[3].toInt() and 0xff)
        return String(blob, 4, len, Charsets.US_ASCII)
    }
}
