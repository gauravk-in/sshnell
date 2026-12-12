package app.sshnell.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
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
import androidx.glance.layout.width
import androidx.glance.action.ActionParameters.Key
import app.sshnell.data.Repository
import app.sshnell.ui.MainActivity

/**
 * One-tap commands for a host: each button runs over SSH in the background and the widget shows
 * the tail of the output. ">_" opens a live terminal for the host straight from the home screen.
 */
class QuickCommandWidget : GlanceAppWidget() {

    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val repo = Repository.get(context)
        provideContent {
            val prefs = currentState<Preferences>()
            val host = repo.host(prefs[WidgetKeys.HOST_ID])
            Content(context, prefs, host?.label, host?.id)
        }
    }

    @Composable
    private fun Content(context: Context, prefs: Preferences, label: String?, hostId: String?) {
        val size = LocalSize.current
        val commands = WidgetJson.decodeCommands(prefs[WidgetKeys.COMMANDS])
        val busy = (prefs[WidgetKeys.BUSY_UNTIL] ?: 0L) > System.currentTimeMillis()
        val output = prefs[WidgetKeys.OUTPUT]
        val error = prefs[WidgetKeys.ERROR]
        val last = prefs[WidgetKeys.LAST_COMMAND]
        val openTerminal = if (hostId != null) actionStartActivity(MainActivity.connectIntent(context, hostId))
        else actionStartActivity(Intent(context, MainActivity::class.java))

        Column(GlanceModifier.fillMaxSize().background(WColors.bg).cornerRadius(20.dp).padding(12.dp)) {
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text2(label ?: "Long-press to set up", bold = true, modifier = GlanceModifier.defaultWeight())
                Box(
                    GlanceModifier.background(WColors.mint).cornerRadius(10.dp).padding(horizontal = 10.dp, vertical = 4.dp)
                        .clickable(openTerminal),
                ) { androidx.glance.text.Text(">_ open", style = txt(WColors.bg, 12.sp, bold = true, mono = true)) }
            }
            Spacer(GlanceModifier.height(8.dp))
            val perRow = if (size.width >= 280.dp) 3 else 2
            commands.take(6).chunked(perRow).forEach { row ->
                Row(GlanceModifier.fillMaxWidth().padding(bottom = 6.dp)) {
                    row.forEachIndexed { i, cmd ->
                        if (i > 0) Spacer(GlanceModifier.width(6.dp))
                        Box(
                            GlanceModifier.defaultWeight().background(WColors.card).cornerRadius(10.dp)
                                .padding(horizontal = 8.dp, vertical = 7.dp)
                                .clickable(actionRunCallback<RunQuickCommandAction>(actionParametersOf(CommandParam to cmd))),
                        ) {
                            androidx.glance.text.Text(cmd, style = txt(WColors.text, 11.sp, mono = true), maxLines = 1)
                        }
                    }
                }
            }
            if (commands.isEmpty() && hostId != null) {
                Text2("No commands picked. Long-press → reconfigure.", muted = true)
            }
            if (size.height >= 150.dp) {
                Column(
                    GlanceModifier.fillMaxWidth().defaultWeight().background(WColors.card).cornerRadius(12.dp).padding(8.dp)
                ) {
                    val head = when {
                        busy -> "$ ${last ?: ""}  running…"
                        last != null -> "$ $last"
                        else -> "Tap a command to run it"
                    }
                    androidx.glance.text.Text(head, style = txt(WColors.mint, 10.sp, mono = true), maxLines = 1)
                    androidx.glance.text.Text(
                        error ?: output ?: "",
                        style = txt(if (error != null) WColors.coral else WColors.text, 10.sp, mono = true),
                        maxLines = ((size.height.value - 120) / 13).toInt().coerceIn(2, 16),
                    )
                }
            }
        }
    }

    @Composable
    private fun Text2(text: String, bold: Boolean = false, muted: Boolean = false, modifier: GlanceModifier = GlanceModifier) {
        androidx.glance.text.Text(text, style = txt(if (muted) WColors.muted else WColors.text, if (bold) 13.sp else 11.sp, bold = bold), maxLines = 1, modifier = modifier)
    }

    companion object {
        val CommandParam = Key<String>("command")
    }
}

class RunQuickCommandAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val cmd = parameters[QuickCommandWidget.CommandParam] ?: return
        WidgetWork.runCommand(context, GlanceAppWidgetManager(context).getAppWidgetId(glanceId), cmd)
    }
}

class QuickCommandWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = QuickCommandWidget()
}
