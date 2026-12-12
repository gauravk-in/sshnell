package app.sshnell.ui

import android.content.Context
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import app.sshnell.R
import app.sshnell.data.Host

/** Long-press launcher shortcuts for recently used hosts ("one tap into a session"). */
object Shortcuts {
    fun reportUsed(context: Context, host: Host) {
        runCatching {
            val info = ShortcutInfoCompat.Builder(context, "host-${host.id}")
                .setShortLabel(host.label.take(24))
                .setLongLabel("Connect to ${host.label}".take(40))
                .setIcon(IconCompat.createWithResource(context, R.drawable.ic_shortcut_terminal))
                .setIntent(MainActivity.connectIntent(context, host.id))
                .build()
            ShortcutManagerCompat.pushDynamicShortcut(context, info)
        }
    }

    fun remove(context: Context, hostId: String) {
        runCatching { ShortcutManagerCompat.removeDynamicShortcuts(context, listOf("host-$hostId")) }
    }
}
