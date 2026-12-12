package app.sshnell.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import app.sshnell.R
import app.sshnell.terminal.SessionManager
import app.sshnell.ui.MainActivity

/** Keeps SSH sessions alive while the app is in the background, with an ongoing notification. */
class SessionService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_DISCONNECT_ALL) {
            SessionManager.closeAll()
            stopSelf()
            return START_NOT_STICKY
        }
        val count = SessionManager.sessions.value.size
        if (count == 0) {
            stopSelf()
            return START_NOT_STICKY
        }
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        ServiceCompat.startForeground(this, NOTIFICATION_ID, buildNotification(this, count), type)
        return START_NOT_STICKY
    }

    companion object {
        private const val CHANNEL_ID = "sessions"
        private const val NOTIFICATION_ID = 42
        private const val ACTION_DISCONNECT_ALL = "app.sshnell.DISCONNECT_ALL"

        fun createChannel(context: Context) {
            val nm = context.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Active sessions", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "Shown while SSH sessions are open"
                    setShowBadge(false)
                }
            )
        }

        /** Starts, updates or stops the service to match the number of open sessions. */
        fun sync(context: Context) {
            val intent = Intent(context, SessionService::class.java)
            if (SessionManager.sessions.value.isEmpty()) {
                context.stopService(intent)
            } else {
                runCatching { ContextCompat.startForegroundService(context, intent) }
            }
        }

        private fun buildNotification(context: Context, count: Int): Notification {
            val open = PendingIntent.getActivity(
                context, 0, Intent(context, MainActivity::class.java).setAction(MainActivity.ACTION_OPEN_TERMINAL)
                    .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            val disconnect = PendingIntent.getService(
                context, 1, Intent(context, SessionService::class.java).setAction(ACTION_DISCONNECT_ALL),
                PendingIntent.FLAG_IMMUTABLE
            )
            val names = SessionManager.sessions.value.joinToString(", ") { it.host.label }
            return NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(if (count == 1) "1 session open" else "$count sessions open")
                .setContentText(names)
                .setOngoing(true)
                .setContentIntent(open)
                .addAction(0, "Disconnect all", disconnect)
                .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
                .build()
        }
    }
}
