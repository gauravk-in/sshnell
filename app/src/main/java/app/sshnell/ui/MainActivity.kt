package app.sshnell.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.navigation.NavHostController
import app.sshnell.terminal.SessionStatus
import app.sshnell.terminal.SshTerminalSession
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import app.sshnell.data.Host
import app.sshnell.data.Repository
import app.sshnell.terminal.SessionManager
import app.sshnell.ui.hosts.HostEditScreen
import app.sshnell.ui.settings.SettingsScreen
import app.sshnell.ui.terminal.TerminalScreen
import app.sshnell.ui.theme.SshnellTheme
import app.sshnell.ui.theme.LocalPalette
import app.sshnell.terminal.TerminalTheme

class MainActivity : ComponentActivity() {

    private var pendingIntent by mutableStateOf<Intent?>(null)
    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        pendingIntent = intent
        setContent {
            SshnellTheme {
                val palette = LocalPalette.current
                LaunchedEffect(palette) {
                    TerminalTheme.apply(palette.terminal)
                    val transparent = android.graphics.Color.TRANSPARENT
                    val bars = if (palette.isLight) SystemBarStyle.light(transparent, transparent) else SystemBarStyle.dark(transparent)
                    enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
                }
                val nav = rememberNavController()
                LaunchedEffect(pendingIntent) {
                    pendingIntent?.let { handleIntent(it, nav) }
                    pendingIntent = null
                }
                NavHost(navController = nav, startDestination = "home") {
                    composable("home") {
                        HomeScreen(
                            onConnect = { host, command -> connect(host, nav, command = command) },
                            onEditHost = { id -> nav.navigate("host/${id ?: "new"}") },
                            onOpenTerminal = { nav.navigate("terminal") { launchSingleTop = true } },
                            onOpenSettings = { nav.navigate("settings") { launchSingleTop = true } },
                        )
                    }
                    composable("host/{id}") { entry ->
                        val id = entry.arguments?.getString("id")?.takeIf { it != "new" }
                        HostEditScreen(hostId = id, onDone = { nav.popBackStack() })
                    }
                    composable("terminal") {
                        TerminalScreen(
                            onBack = { nav.popBackStack() },
                            onNewConnection = { nav.popBackStack("home", inclusive = false) },
                            onOpenSettings = { nav.navigate("settings") { launchSingleTop = true } },
                        )
                    }
                    composable("settings") {
                        SettingsScreen(onBack = { nav.popBackStack() })
                    }
                }
                PaywallDialog()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        pendingIntent = intent
    }

    private fun connect(host: Host, nav: NavHostController, focusExisting: Boolean = false, command: String? = null) {
        val reuse = focusExisting && SessionManager.hasLiveSession(host)
        if (!reuse && !SessionManager.canOpenAnother()) {
            // Free tier: one session at a time. Offer Pro, or swap the current session for this host.
            Paywall.show(host.label) {
                SessionManager.sessions.value.forEach { SessionManager.close(it.id) }
                connect(host, nav, focusExisting, command)
            }
            return
        }
        maybeAskNotificationPermission()
        val session = if (focusExisting) SessionManager.openOrFocus(host) else SessionManager.open(host)
        Shortcuts.reportUsed(this, host)
        command?.takeIf { it.isNotBlank() }?.let { queueCommand(session, it) }
        nav.navigate("terminal") { launchSingleTop = true }
    }

    private fun handleIntent(intent: Intent, nav: NavHostController) {
        when (intent.action) {
            ACTION_OPEN_TERMINAL -> if (SessionManager.sessions.value.isNotEmpty()) nav.navigate("terminal") { launchSingleTop = true }
            ACTION_CONNECT -> {
                val host = Repository.get(this).host(intent.getStringExtra(EXTRA_HOST_ID)) ?: return
                connect(host, nav, focusExisting = true, command = intent.getStringExtra(EXTRA_COMMAND))
            }
        }
    }

    /** Runs [cmd] as soon as the session is connected. */
    private fun queueCommand(session: SshTerminalSession, cmd: String) {
        lifecycleScope.launch {
            val st = session.state.first { it.status == SessionStatus.CONNECTED || it.status == SessionStatus.FAILED }
            if (st.status == SessionStatus.CONNECTED) {
                delay(400) // let the prompt appear
                session.runCommand(cmd)
            }
        }
    }

    private fun maybeAskNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    companion object {
        const val ACTION_OPEN_TERMINAL = "app.sshnell.OPEN_TERMINAL"
        const val ACTION_CONNECT = "app.sshnell.CONNECT"
        const val EXTRA_HOST_ID = "hostId"
        const val EXTRA_COMMAND = "command"

        fun connectIntent(context: android.content.Context, hostId: String, command: String? = null): Intent =
            Intent(context, MainActivity::class.java)
                .setAction(ACTION_CONNECT)
                .putExtra(EXTRA_HOST_ID, hostId)
                .apply { if (command != null) putExtra(EXTRA_COMMAND, command) }
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    }
}
