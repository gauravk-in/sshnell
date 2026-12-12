package app.sshnell.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import app.sshnell.data.Repository
import app.sshnell.ui.MainActivity
import app.sshnell.ui.SectionLabel
import app.sshnell.ui.theme.Brand
import app.sshnell.ui.theme.MonoFamily
import app.sshnell.ui.theme.SshnellTheme
import kotlinx.coroutines.launch

/** Lets the user pick a host (and, for quick-command widgets, which commands) when placing a widget. */
class WidgetConfigActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val appWidgetId = intent?.extras?.getInt(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        setResult(RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId))
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) { finish(); return }

        val provider = AppWidgetManager.getInstance(this).getAppWidgetInfo(appWidgetId)?.provider?.className
        val isQuick = provider == QuickCommandWidgetReceiver::class.java.name
        val repo = Repository.get(this)

        setContent {
            SshnellTheme {
              androidx.compose.material3.Surface(color = MaterialTheme.colorScheme.background) {
                val data by repo.data.collectAsStateWithLifecycle()
                var hostId by remember { mutableStateOf(data.hosts.maxByOrNull { it.lastConnected }?.id) }
                val chosen = remember { mutableStateListOf<String>().apply { addAll(data.snippets.take(3).map { it.command }) } }
                var custom by remember { mutableStateOf("") }
                val scope = rememberCoroutineScope()

                Column(
                    Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).systemBarsPadding().imePadding()
                ) {
                    Text(
                        if (isQuick) "Quick-command widget" else "Server monitor widget",
                        style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier.padding(start = 20.dp, top = 20.dp, end = 20.dp),
                    )
                    Text(
                        if (isQuick) "Pick a host and up to six commands. Tapping one runs it in the background and shows the output on your home screen."
                        else "Shows CPU, memory, disk and top processes. Refreshes every 15 minutes, on ⟳, or every 3 s for a minute with LIVE.",
                        color = Brand.Muted, style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                    )
                    LazyColumn(Modifier.weight(1f)) {
                        item { SectionLabel("Host") }
                        if (data.hosts.isEmpty()) item {
                            Text("Add a host in SSHnell first.", color = Brand.Amber, modifier = Modifier.padding(horizontal = 20.dp))
                            TextButton(onClick = { startActivity(Intent(this@WidgetConfigActivity, MainActivity::class.java)) }, modifier = Modifier.padding(horizontal = 12.dp)) { Text("Open SSHnell") }
                        }
                        items(data.hosts, key = { it.id }) { h ->
                            Row(
                                Modifier.fillMaxWidth().clickable { hostId = h.id }.padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                RadioButton(selected = hostId == h.id, onClick = { hostId = h.id })
                                Column {
                                    Text(h.label)
                                    Text(h.displayAddress, fontFamily = MonoFamily, fontSize = 12.sp, color = Brand.Muted)
                                }
                            }
                        }
                        if (isQuick) {
                            item { SectionLabel("Commands (${chosen.size}/6)") }
                            val options = (data.snippets.map { it.command } + chosen).distinct()
                            items(options, key = { "c-$it" }) { cmd ->
                                val checked = cmd in chosen
                                Row(
                                    Modifier.fillMaxWidth().clickable {
                                        if (checked) chosen.remove(cmd) else if (chosen.size < 6) chosen.add(cmd)
                                    }.padding(horizontal = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Checkbox(checked = checked, onCheckedChange = {
                                        if (checked) chosen.remove(cmd) else if (chosen.size < 6) chosen.add(cmd)
                                    })
                                    Text(cmd, fontFamily = MonoFamily, fontSize = 13.sp, maxLines = 1)
                                }
                            }
                            item {
                                Row(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    OutlinedTextField(custom, { custom = it }, label = { Text("Add a command") }, singleLine = true, modifier = Modifier.weight(1f))
                                    Spacer(Modifier.width(8.dp))
                                    TextButton(enabled = custom.isNotBlank() && chosen.size < 6, onClick = { chosen.add(custom.trim()); custom = "" }) { Text("Add") }
                                }
                            }
                        }
                    }
                    Button(
                        enabled = hostId != null && (!isQuick || chosen.isNotEmpty()),
                        onClick = {
                            scope.launch {
                                val glanceId = GlanceAppWidgetManager(this@WidgetConfigActivity).getGlanceIdBy(appWidgetId)
                                editWidgetState(this@WidgetConfigActivity, glanceId) {
                                    it[WidgetKeys.HOST_ID] = hostId!!
                                    it.remove(WidgetKeys.STATS); it.remove(WidgetKeys.OUTPUT); it.remove(WidgetKeys.ERROR); it.remove(WidgetKeys.LAST_COMMAND)
                                    if (isQuick) it[WidgetKeys.COMMANDS] = WidgetJson.encodeCommands(chosen.toList())
                                }
                                if (isQuick) QuickCommandWidget().update(this@WidgetConfigActivity, glanceId)
                                else {
                                    MonitorWidget().update(this@WidgetConfigActivity, glanceId)
                                    WidgetWork.schedulePeriodic(this@WidgetConfigActivity)
                                    WidgetWork.refresh(this@WidgetConfigActivity, appWidgetId)
                                }
                                setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId))
                                finish()
                            }
                        },
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Brand.Mint, contentColor = Brand.Ink),
                        modifier = Modifier.fillMaxWidth().padding(20.dp).height(52.dp),
                    ) { Text("Add widget") }
                }
              }
            }
        }
    }
}
