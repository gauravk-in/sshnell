package app.sshnell

import android.app.Application
import app.sshnell.billing.Pro
import app.sshnell.data.Repository
import app.sshnell.service.SessionService
import app.sshnell.terminal.SessionManager
import app.sshnell.terminal.TerminalTheme
import org.bouncycastle.jce.provider.BouncyCastleProvider
import java.security.Security

class SshnellApp : Application() {
    override fun onCreate() {
        super.onCreate()
        installBouncyCastle()
        TerminalTheme.install()
        Repository.get(this)
        SessionManager.init(this)
        SessionService.createChannel(this)
        Pro.init(this)
    }

    companion object {
        /** Android ships a cut-down "BC" provider; sshj needs the full one for Ed25519/ChaCha etc. */
        fun installBouncyCastle() {
            if (Security.getProvider("BC")?.javaClass == BouncyCastleProvider::class.java) return
            Security.removeProvider("BC")
            Security.addProvider(BouncyCastleProvider())
        }
    }
}
