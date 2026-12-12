package app.sshnell.screens

import android.app.WallpaperManager
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.util.Log
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import app.sshnell.billing.Pro
import app.sshnell.data.AuthType
import app.sshnell.data.Host
import app.sshnell.data.Repository
import app.sshnell.data.SshKey
import app.sshnell.ssh.KeyAlgorithm
import app.sshnell.ssh.KeyTools
import app.sshnell.ssh.SshConnector
import app.sshnell.terminal.SessionManager
import app.sshnell.terminal.SessionStatus
import app.sshnell.terminal.SshTerminalSession
import app.sshnell.widget.MonitorWidget
import app.sshnell.widget.MonitorWidgetReceiver
import app.sshnell.widget.QuickCommandWidget
import app.sshnell.widget.QuickCommandWidgetReceiver
import app.sshnell.widget.WidgetJson
import app.sshnell.widget.WidgetKeys
import app.sshnell.widget.WidgetWork
import app.sshnell.widget.editWidgetState
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import java.util.regex.Pattern

/**
 * Drives the app through its main screens with made-up hosts and saves Play Store screenshots to
 * /data/local/tmp/shots on the device. Run by .github/workflows/screenshots.yml, which also starts the demo SSH
 * server (scripts/screenshots/demo-server.sh) that every demo host is routed to.
 */
@RunWith(AndroidJUnit4::class)
class StoreScreenshots {

    private val instr = InstrumentationRegistry.getInstrumentation()
    private val ctx = instr.targetContext
    private val device = UiDevice.getInstance(instr)
    private val repo by lazy { Repository.get(ctx) }
    private val pkg = ctx.packageName
    private val failures = mutableListOf<String>()

    private val demoPassword = "sshnell-demo"
    private lateinit var atlas: Host
    private lateinit var web: Host
    private lateinit var pi: Host

    @Test
    fun captureStoreScreenshots() {
        setUpDevice()
        seedData()
        launchApp()

        step("01_hosts") { waitText("atlas"); shot("01_hosts") }
        step("02_keys") { click(By.text("Keys")); waitText("Pixel 9"); shot("02_keys"); click(By.text("Hosts")) }
        step("03_htop") {
            val s = connectFromList("atlas")
            runCmd(s, "htop")
            Thread.sleep(3500)
            shot("03_htop")
        }
        step("04_vim") {
            back(); val s = connectFromList("pi-home")
            runCmd(s, "vim scripts/sensors.py")
            Thread.sleep(2500)
            shot("04_vim")
        }
        step("05_git") {
            back(); val s = connectFromList("web-01")
            runCmd(s, "cd shop-api && git log --oneline --graph --decorate -n 12")
            Thread.sleep(1500)
            runCmd(s, "git status -sb")
            Thread.sleep(1200)
            onMain { s.sendText("git st") }
            Thread.sleep(1200)
            shot("05_tabs_autocomplete")
            // With the keyboard: shortcut keys + command bar + phone keyboard
            device.click(device.displayWidth / 2, device.displayHeight / 3) // tap the terminal: keyboard
            Thread.sleep(2500)
            shot("06_keyboard_shortcuts")
            device.pressBack() // hides the keyboard
            Thread.sleep(800)
            returnToTerminal()
            onMain { s.sendText("\u0015") }
        }
        step("07_gestures") {
            click(By.desc("More"))
            click(By.text("Gestures & keys"))
            Thread.sleep(1200)
            shot("07_gestures_help")
            device.pressBack()
            Thread.sleep(800)
        }
        step("08_split") {
            // atlas (htop) on the left, web-01 on the right
            val sessions = SessionManager.sessions.value
            sessions.firstOrNull { it.host.id == atlas.id }?.let { a -> onMain { SessionManager.setActive(a.id) } }
            device.setOrientationLandscape()
            Thread.sleep(2500)
            click(By.desc("Split screen"))
            Thread.sleep(3000)
            shot("08_split_landscape")
            device.findObject(By.desc("Single pane"))?.click()
            device.setOrientationNatural()
            device.unfreezeRotation()
            Thread.sleep(2000)
        }
        step("09_light") {
            SessionManager.sessions.value.firstOrNull { it.host.id == web.id }?.let { w -> onMain { SessionManager.setActive(w.id) } }
            repo.updateSettings { it.copy(themeId = "tag") }
            Thread.sleep(1500)
            shot("09_light_theme")
        }
        step("10_settings") {
            repo.updateSettings { it.copy(themeId = "ozean") }
            click(By.desc("More"))
            click(By.text("Settings"))
            waitText("Settings")
            Thread.sleep(1000)
            shot("10_settings_themes")
            back()
            repo.updateSettings { it.copy(themeId = "nacht") }
        }
        step("11_paywall") {
            Pro.forceForTesting = false
            back()
            waitText("atlas")
            click(By.text("nas"))
            Thread.sleep(1500)
            shot("11_paywall")
            device.pressBack()
            Thread.sleep(800)
            Pro.forceForTesting = true
        }
        step("12_widgets") { widgets() }

        Log.i(TAG, "Done. Failures: $failures")
        sh("echo '${failures.joinToString(";").replace("'", "")}' > /data/local/tmp/shots/failures.txt")
    }

    // ---- Setup --------------------------------------------------------------------------------

    private fun setUpDevice() {
        sh("mkdir -p /data/local/tmp/shots")
        sh("pm grant $pkg android.permission.POST_NOTIFICATIONS")
        sh("settings put system screen_off_timeout 1800000")
        sh("svc power stayon true")
        // Clean status bar: fixed clock, full battery, no notification icons.
        sh("settings put global sysui_demo_allowed 1")
        demo("enter")
        demo("clock -e hhmm 0941")
        demo("battery -e level 100 -e plugged false")
        demo("network -e wifi show -e level 4 -e fully true")
        demo("network -e mobile show -e datatype none -e level 4 -e fully true")
        demo("notifications -e visible false")
        SshConnector.testRoute = { _ -> "10.0.2.2" to 2222 }
        Pro.forceForTesting = true
    }

    private fun demo(cmd: String) {
        val parts = cmd.split(" ")
        sh("am broadcast -a com.android.systemui.demo -e command ${parts[0]} ${parts.drop(1).joinToString(" ")}")
    }

    private fun seedData() {
        val pixel = KeyTools.generate(KeyAlgorithm.ED25519, "pixel9@sshnell")
        val laptop = KeyTools.generate(KeyAlgorithm.ECDSA_P256, "work-laptop")
        val pixelKey = SshKey(name = "Pixel 9", type = pixel.type, privateKey = pixel.privateKey, publicKey = pixel.publicKey, fingerprint = pixel.fingerprint)
        val laptopKey = SshKey(name = "Work laptop (imported)", type = laptop.type, privateKey = laptop.privateKey, publicKey = laptop.publicKey, fingerprint = laptop.fingerprint)
        repo.upsertKey(pixelKey)
        repo.upsertKey(laptopKey)

        val t = System.currentTimeMillis()
        atlas = Host(label = "atlas", hostname = "atlas.example.com", username = "deploy", authType = AuthType.KEY, keyId = pixelKey.id, colorIndex = 0, lastConnected = t - 60_000)
        web = Host(label = "web-01", hostname = "web-01.example.com", username = "dev", authType = AuthType.KEY, keyId = pixelKey.id, colorIndex = 1, lastConnected = t - 120_000)
        pi = Host(label = "pi-home", hostname = "192.168.1.20", username = "pi", authType = AuthType.PASSWORD, password = demoPassword, colorIndex = 3, lastConnected = t - 180_000)
        val bastion = Host(label = "bastion", hostname = "bastion.example.net", username = "ops", authType = AuthType.KEY, keyId = laptopKey.id, colorIndex = 2, lastConnected = t - 240_000)
        val db = Host(label = "db-primary", hostname = "10.0.4.12", username = "postgres", authType = AuthType.KEY, keyId = laptopKey.id, colorIndex = 4, jumpHostId = bastion.id, lastConnected = t - 300_000)
        val nas = Host(label = "nas", hostname = "nas.local", port = 2200, username = "admin", authType = AuthType.PASSWORD, password = demoPassword, colorIndex = 5, lastConnected = t - 360_000)
        listOf(atlas, web, pi, bastion, db, nas).forEach { repo.upsertHost(it) }

        // Install the phone's key on the demo accounts (with the password), like "Install on a host" does.
        for ((user, host) in listOf("deploy" to atlas, "dev" to web)) {
            val viaPassword = host.copy(authType = AuthType.PASSWORD, password = demoPassword)
            runCatching {
                SshConnector.runOnce(
                    repo, viaPassword,
                    "mkdir -p ~/.ssh && chmod 700 ~/.ssh && echo '${pixel.publicKey.trim()}' >> ~/.ssh/authorized_keys && chmod 600 ~/.ssh/authorized_keys",
                )
            }.onFailure { Log.e(TAG, "Key install for $user failed, falling back to password", it); repo.upsertHost(host.copy(authType = AuthType.PASSWORD, password = demoPassword)) }
        }

        listOf(
            "git status", "git pull --rebase", "git log --oneline --graph", "git stash pop", "docker compose up -d",
            "docker ps", "sudo systemctl restart nginx", "tail -f /var/log/nginx/access.log", "htop", "df -h",
        ).forEach { repo.recordCommand(it, web.id) }
        repo.updateSettings { it.copy(themeId = "nacht", fontSizeSp = 12) }
        Thread.sleep(2000) // let the vault save
    }

    private fun launchApp() {
        val intent = ctx.packageManager.getLaunchIntentForPackage(pkg)!!
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        ctx.startActivity(intent)
        device.wait(Until.hasObject(By.pkg(pkg).depth(0)), 15_000)
        Thread.sleep(1500)
    }

    // ---- Widgets ------------------------------------------------------------------------------

    private fun widgets() {
        setWallpaper()
        launchApp()
        val awm = AppWidgetManager.getInstance(ctx)
        pinWidget(awm, ComponentName(ctx, MonitorWidgetReceiver::class.java))
        launchApp()
        pinWidget(awm, ComponentName(ctx, QuickCommandWidgetReceiver::class.java))

        runBlocking {
            val gm = GlanceAppWidgetManager(ctx)
            awm.getAppWidgetIds(ComponentName(ctx, MonitorWidgetReceiver::class.java)).forEach { id ->
                val gid = gm.getGlanceIdBy(id)
                editWidgetState(ctx, gid) { it[WidgetKeys.HOST_ID] = atlas.id }
                MonitorWidget().update(ctx, gid)
                WidgetWork.refresh(ctx, id)
            }
            awm.getAppWidgetIds(ComponentName(ctx, QuickCommandWidgetReceiver::class.java)).forEach { id ->
                val gid = gm.getGlanceIdBy(id)
                editWidgetState(ctx, gid) {
                    it[WidgetKeys.HOST_ID] = web.id
                    it[WidgetKeys.COMMANDS] = WidgetJson.encodeCommands(listOf("uptime", "df -h /", "free -h", "git -C shop-api pull"))
                }
                QuickCommandWidget().update(ctx, gid)
                WidgetWork.runCommand(ctx, id, "uptime")
            }
        }
        device.pressHome()
        demo("enter"); demo("clock -e hhmm 0941"); demo("notifications -e visible false")
        Thread.sleep(12_000)
        shot("12_widgets_home")
    }

    private fun pinWidget(awm: AppWidgetManager, provider: ComponentName) {
        if (!awm.isRequestPinAppWidgetSupported) { Log.w(TAG, "Launcher can't pin widgets"); return }
        onMain { awm.requestPinAppWidget(provider, null, null) }
        val add = device.wait(Until.findObject(By.text(Pattern.compile("(?i)(add to home screen|add automatically|add)"))), 8_000)
        if (add == null) { Log.w(TAG, "No pin dialog for $provider"); sh("screencap -p /data/local/tmp/shots/debug_pin.png"); return }
        add.click()
        Thread.sleep(2500)
        // Some launchers open the widget's configuration screen after pinning.
        if (device.hasObject(By.text("Add widget"))) {
            device.findObject(By.text(if (provider.className.contains("Monitor")) "atlas" else "web-01"))?.click()
            click(By.text("Add widget"))
            Thread.sleep(1500)
        }
    }

    private fun setWallpaper() {
        runCatching {
            val w = 1080; val h = 2400
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            c.drawPaint(Paint().apply { shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), 0xFF0B1F2A.toInt(), 0xFF111827.toInt(), Shader.TileMode.CLAMP) })
            c.drawPaint(Paint().apply { shader = RadialGradient(w * 0.85f, h * 0.15f, w * 0.9f, 0x664FF0B4, 0x004FF0B4, Shader.TileMode.CLAMP) })
            c.drawPaint(Paint().apply { shader = RadialGradient(w * 0.1f, h * 0.85f, w * 0.9f, 0x557AA7FF, 0x007AA7FF, Shader.TileMode.CLAMP) })
            WallpaperManager.getInstance(ctx).setBitmap(bmp, null, true, WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK)
        }.onFailure { Log.w(TAG, "Wallpaper failed", it) }
    }

    // ---- Helpers ------------------------------------------------------------------------------

    private fun connectFromList(label: String): SshTerminalSession {
        val before = SessionManager.sessions.value.map { it.id }.toSet()
        waitText(label)
        click(By.text(label))
        val deadline = System.currentTimeMillis() + 15_000
        var s: SshTerminalSession? = null
        while (s == null && System.currentTimeMillis() < deadline) {
            s = SessionManager.sessions.value.firstOrNull { it.id !in before }
            if (s == null) Thread.sleep(200)
        }
        checkNotNull(s) { "No session opened for $label" }
        val end = System.currentTimeMillis() + 30_000
        while (s.state.value.status != SessionStatus.CONNECTED && System.currentTimeMillis() < end) {
            if (s.state.value.status == SessionStatus.FAILED) error("Connect to $label failed: ${s.state.value.message}")
            Thread.sleep(250)
        }
        check(s.state.value.status == SessionStatus.CONNECTED) { "Timed out connecting to $label" }
        Thread.sleep(1500)
        return s
    }

    private fun returnToTerminal() {
        if (device.hasObject(By.desc("New connection"))) return
        device.findObject(By.textContains("live session"))?.click() ?: run { launchApp(); device.findObject(By.textContains("live session"))?.click() }
        Thread.sleep(1200)
    }

    private fun runCmd(s: SshTerminalSession, cmd: String) = onMain { s.runCommand(cmd) }

    private fun back() {
        // In the terminal, the back arrow (desc "Hosts") returns to the host list.
        device.findObject(By.desc("Hosts"))?.click() ?: device.pressBack()
        Thread.sleep(1200)
    }

    private fun click(selector: androidx.test.uiautomator.BySelector) {
        val o = device.wait(Until.findObject(selector), 10_000) ?: error("Not found: $selector")
        o.click()
        Thread.sleep(700)
    }

    private fun waitText(text: String) {
        device.wait(Until.hasObject(By.text(text)), 15_000) || error("Text not shown: $text")
    }

    private fun shot(name: String) {
        device.waitForIdle()
        Thread.sleep(600)
        sh("screencap -p /data/local/tmp/shots/$name.png")
        Log.i(TAG, "Saved $name")
    }

    private fun step(name: String, block: () -> Unit) {
        try {
            block()
        } catch (t: Throwable) {
            Log.e(TAG, "Step $name failed", t)
            failures += "$name: ${t.message}"
            runCatching { sh("screencap -p /data/local/tmp/shots/failed_$name.png") }
        }
    }

    private fun onMain(block: () -> Unit) = instr.runOnMainSync(block)

    private fun sh(cmd: String): String = device.executeShellCommand(cmd)

    companion object { private const val TAG = "StoreScreenshots" }
}
