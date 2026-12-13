package app.sshnell.screens

import android.content.Intent
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import app.sshnell.data.AuthType
import app.sshnell.data.Host
import app.sshnell.data.Repository
import app.sshnell.ssh.SshConnector
import app.sshnell.terminal.SessionManager
import app.sshnell.terminal.SessionStatus
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Walkthrough for the Play Console foreground service declaration. scripts/screenshots/capture.sh records the
 * screen while this runs: the user opens an SSH session and starts a long command, leaves the app, the
 * "session open" notification of the special-use foreground service is shown, and on return the command has kept
 * running. Uses the same throwaway demo server as [StoreScreenshots].
 */
@RunWith(AndroidJUnit4::class)
class FgsDemoVideo {
    private val instr = InstrumentationRegistry.getInstrumentation()
    private val ctx = instr.targetContext
    private val device = UiDevice.getInstance(instr)
    private val pkg = ctx.packageName

    @Test
    fun recordForegroundServiceDemo() {
        device.executeShellCommand("pm grant $pkg android.permission.POST_NOTIFICATIONS")
        device.executeShellCommand("am broadcast -a com.android.systemui.demo -e command exit")
        SshConnector.testRoute = { _ -> "10.0.2.2" to 2222 }
        val repo = Repository.get(ctx)
        onMain { SessionManager.sessions.value.forEach { SessionManager.close(it.id) } }
        val host = repo.data.value.hosts.firstOrNull { it.label == "web-01" }
            ?: Host(label = "web-01", hostname = "web-01.example.com", username = "dev", authType = AuthType.PASSWORD,
                password = "sshnell-demo", colorIndex = 1, lastConnected = System.currentTimeMillis()).also { repo.upsertHost(it) }
        Thread.sleep(1500)
        device.pressHome()
        Thread.sleep(1000)

        // 1. Open the app and connect.
        ctx.startActivity(ctx.packageManager.getLaunchIntentForPackage(pkg)!!.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        device.wait(Until.hasObject(By.text(host.label)), 15_000)
        Thread.sleep(2500)
        device.findObject(By.text(host.label)).click()
        val deadline = System.currentTimeMillis() + 30_000
        while (System.currentTimeMillis() < deadline &&
            SessionManager.sessions.value.none { it.state.value.status == SessionStatus.CONNECTED }
        ) {
            SessionManager.sessions.value.firstOrNull { it.state.value.hostKeyQuestion != null }?.let { q ->
                Thread.sleep(1500); onMain { q.answerHostKey(true) }
            }
            Thread.sleep(250)
        }
        val s = SessionManager.sessions.value.first()
        Thread.sleep(1500)

        // 2. Start a long-running command the user wants to keep going.
        onMain { s.runCommand("for i in \$(seq 1 300); do echo \"\$(date +%T)  deploying... step \$i\"; sleep 1; done") }
        Thread.sleep(6000)

        // 3. Leave the app: the foreground service keeps the SSH connection open; show its notification.
        device.pressHome()
        Thread.sleep(3000)
        device.openNotification()
        Thread.sleep(6000)
        device.pressBack()
        Thread.sleep(8000)

        // 4. Come back via the notification: the command kept running while the app was in the background.
        device.openNotification()
        Thread.sleep(2000)
        device.wait(Until.findObject(By.textContains("session open")), 5_000)?.click()
            ?: ctx.startActivity(ctx.packageManager.getLaunchIntentForPackage(pkg)!!.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        Thread.sleep(8000)

        // 5. Disconnecting ends the foreground service and its notification.
        onMain { SessionManager.sessions.value.forEach { SessionManager.close(it.id) } }
        Thread.sleep(2000)
        device.openNotification()
        Thread.sleep(3000)
        device.pressBack()
        Log.i("FgsDemoVideo", "Done")
    }

    private fun onMain(block: () -> Unit) = instr.runOnMainSync(block)
}
