package app.sshnell.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontFamily
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import app.sshnell.R
import app.sshnell.data.Repository
import app.sshnell.ssh.ServerStats
import app.sshnell.ssh.formatKb
import app.sshnell.ssh.formatUptime
import app.sshnell.ui.MainActivity
import java.text.DateFormat
import java.util.Date

internal object WColors {
    val bg = Color(0xFF0B0F14)
    val card = Color(0xFF18202A)
    val text = Color(0xFFE6EBF1)
    val muted = Color(0xFF8B98A8)
    val mint = Color(0xFF4FF0B4)
    val amber = Color(0xFFF5C66B)
    val coral = Color(0xFFFF6B6B)
    val track = Color(0xFF2C3946)
}

internal fun txt(color: Color = WColors.text, size: TextUnit = 12.sp, bold: Boolean = false, mono: Boolean = false) = TextStyle(
    color = ColorProvider(color),
    fontSize = size,
    fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
    fontFamily = if (mono) FontFamily.Monospace else null,
)

internal fun levelColor(pct: Float) = when {
    pct >= 85f -> WColors.coral
    pct >= 60f -> WColors.amber
    else -> WColors.mint
}

/** Live-ish server monitor: CPU, load, memory, disk, uptime and top processes. */
class MonitorWidget : GlanceAppWidget() {

    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val appWidgetId = GlanceAppWidgetManager(context).getAppWidgetId(id)
        val repo = Repository.get(context)
        provideContent {
            val prefs = currentState<Preferences>()
            val host = repo.host(prefs[WidgetKeys.HOST_ID])
            Content(context, appWidgetId, prefs, host?.label, host?.id)
        }
    }

    @Composable
    private fun Content(context: Context, appWidgetId: Int, prefs: Preferences, label: String?, hostId: String?) {
        val size = LocalSize.current
        val stats = WidgetJson.decodeStats(prefs[WidgetKeys.STATS])
        val error = prefs[WidgetKeys.ERROR]
        val now = System.currentTimeMillis()
        val busy = (prefs[WidgetKeys.BUSY_UNTIL] ?: 0L) > now
        val live = (prefs[WidgetKeys.LIVE_UNTIL] ?: 0L) > now
        val open = if (hostId != null) actionStartActivity(MainActivity.connectIntent(context, hostId))
        else actionStartActivity(Intent(context, MainActivity::class.java))

        Column(
            GlanceModifier.fillMaxSize().background(WColors.bg).cornerRadius(20.dp).padding(12.dp)
        ) {
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(GlanceModifier.size(8.dp).cornerRadius(4.dp).background(if (live) WColors.mint else if (error != null) WColors.coral else WColors.muted)) {}
                Spacer(GlanceModifier.width(6.dp))
                Text(
                    label ?: "Tap to set up",
                    style = txt(bold = true, size = 13.sp),
                    maxLines = 1,
                    modifier = GlanceModifier.defaultWeight().clickable(open),
                )
                Text(
                    if (live) "LIVE" else "LIVE ▸",
                    style = txt(if (live) WColors.mint else WColors.muted, 11.sp, bold = true),
                    modifier = GlanceModifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        .clickable(actionRunCallback<LiveStatsAction>()),
                )
                Image(
                    ImageProvider(R.drawable.ic_widget_refresh), "Refresh",
                    modifier = GlanceModifier.size(22.dp).padding(2.dp).clickable(actionRunCallback<RefreshStatsAction>()),
                )
            }
            Spacer(GlanceModifier.height(8.dp))
            if (stats == null) {
                Text(
                    when {
                        error != null -> error
                        busy -> "Fetching…"
                        label == null -> "Long-press the widget to pick a host."
                        else -> "Tap ⟳ to load stats."
                    },
                    style = txt(if (error != null) WColors.coral else WColors.muted),
                    modifier = GlanceModifier.clickable(open),
                )
            } else {
                Column(GlanceModifier.fillMaxWidth().clickable(open)) {
                    Meter("CPU", stats.cpuPercent, "%.0f%%".format(stats.cpuPercent), "load ${"%.2f".format(stats.load1)} · ${stats.cores} cores")
                    Spacer(GlanceModifier.height(6.dp))
                    Meter("MEM", stats.memPercent, "%.0f%%".format(stats.memPercent), "${formatKb(stats.memUsedKb)} / ${formatKb(stats.memTotalKb)}")
                    Spacer(GlanceModifier.height(6.dp))
                    Meter("DISK", stats.diskPercent, "%.0f%%".format(stats.diskPercent), "${formatKb(stats.diskUsedKb)} / ${formatKb(stats.diskTotalKb)}")
                    if (size.height >= 200.dp && stats.processes.isNotEmpty()) {
                        Spacer(GlanceModifier.height(8.dp))
                        Row(GlanceModifier.fillMaxWidth()) {
                            Text("PID", style = txt(WColors.muted, 10.sp, mono = true), modifier = GlanceModifier.width(52.dp))
                            Text("CPU%", style = txt(WColors.muted, 10.sp, mono = true), modifier = GlanceModifier.width(44.dp))
                            Text("MEM%", style = txt(WColors.muted, 10.sp, mono = true), modifier = GlanceModifier.width(44.dp))
                            Text("COMMAND", style = txt(WColors.muted, 10.sp, mono = true))
                        }
                        val rows = ((size.height.value - 190) / 16).toInt().coerceIn(1, 6)
                        stats.processes.take(rows).forEach { p ->
                            Row(GlanceModifier.fillMaxWidth()) {
                                Text(p.pid.toString(), style = txt(size = 11.sp, mono = true), modifier = GlanceModifier.width(52.dp))
                                Text("%.1f".format(p.cpu), style = txt(levelColor(p.cpu / stats.cores), 11.sp, mono = true), modifier = GlanceModifier.width(44.dp))
                                Text("%.1f".format(p.mem), style = txt(size = 11.sp, mono = true), modifier = GlanceModifier.width(44.dp))
                                Text(p.command, style = txt(size = 11.sp, mono = true), maxLines = 1)
                            }
                        }
                    }
                    Spacer(GlanceModifier.defaultWeight())
                    val updated = prefs[WidgetKeys.UPDATED]?.let { DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(it)) } ?: "–"
                    Text(
                        "up ${formatUptime(stats.uptimeSeconds)} · ${if (busy) "refreshing…" else "updated $updated"}" + (error?.let { " · ⚠" } ?: ""),
                        style = txt(WColors.muted, 10.sp),
                        maxLines = 1,
                    )
                }
            }
        }
    }

    @Composable
    private fun Meter(name: String, pct: Float, value: String, detail: String) {
        Column(GlanceModifier.fillMaxWidth()) {
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(name, style = txt(WColors.muted, 10.sp, bold = true, mono = true), modifier = GlanceModifier.width(38.dp))
                Text(value, style = txt(levelColor(pct), 12.sp, bold = true, mono = true), modifier = GlanceModifier.width(44.dp))
                Text(detail, style = txt(WColors.muted, 10.sp), maxLines = 1)
            }
            Spacer(GlanceModifier.height(3.dp))
            LinearProgressIndicator(
                progress = (pct / 100f).coerceIn(0f, 1f),
                modifier = GlanceModifier.fillMaxWidth().height(5.dp),
                color = ColorProvider(levelColor(pct)),
                backgroundColor = ColorProvider(WColors.track),
            )
        }
    }
}

class RefreshStatsAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        WidgetWork.refresh(context, GlanceAppWidgetManager(context).getAppWidgetId(glanceId))
    }
}

class LiveStatsAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        WidgetWork.refresh(context, GlanceAppWidgetManager(context).getAppWidgetId(glanceId), live = true)
    }
}

class MonitorWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MonitorWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WidgetWork.schedulePeriodic(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        WidgetWork.cancelPeriodic(context)
    }
}

