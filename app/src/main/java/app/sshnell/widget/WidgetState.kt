package app.sshnell.widget

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.state.PreferencesGlanceStateDefinition
import app.sshnell.ssh.ServerStats
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/** Keys stored in each widget's Glance preferences state. */
object WidgetKeys {
    val HOST_ID = stringPreferencesKey("hostId")
    val COMMANDS = stringPreferencesKey("commands")       // JSON list of commands (quick-command widget)
    val STATS = stringPreferencesKey("stats")             // JSON ServerStats (monitor widget)
    val OUTPUT = stringPreferencesKey("output")           // last command output (quick-command widget)
    val LAST_COMMAND = stringPreferencesKey("lastCommand")
    val ERROR = stringPreferencesKey("error")
    val UPDATED = longPreferencesKey("updated")
    val BUSY_UNTIL = longPreferencesKey("busyUntil")
    val LIVE_UNTIL = longPreferencesKey("liveUntil")
}

object WidgetJson {
    private val json = Json { ignoreUnknownKeys = true }
    fun encodeStats(s: ServerStats): String = json.encodeToString(ServerStats.serializer(), s)
    fun decodeStats(s: String?): ServerStats? = s?.let { runCatching { json.decodeFromString(ServerStats.serializer(), it) }.getOrNull() }
    fun encodeCommands(c: List<String>): String = json.encodeToString(ListSerializer(String.serializer()), c)
    fun decodeCommands(s: String?): List<String> =
        s?.let { runCatching { json.decodeFromString(ListSerializer(String.serializer()), it) }.getOrNull() } ?: emptyList()
}

suspend fun readWidgetState(context: Context, glanceId: GlanceId): Preferences =
    getAppWidgetState(context, PreferencesGlanceStateDefinition, glanceId)

suspend fun editWidgetState(context: Context, glanceId: GlanceId, block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
    updateAppWidgetState(context, PreferencesGlanceStateDefinition, glanceId) { prefs ->
        prefs.toMutablePreferences().apply(block)
    }
}

suspend fun glanceIdFor(context: Context, appWidgetId: Int): GlanceId? =
    runCatching { GlanceAppWidgetManager(context).getGlanceIdBy(appWidgetId) }.getOrNull()
