package app.sshnell.widget

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import app.sshnell.SshnellApp
import app.sshnell.data.Repository
import app.sshnell.ssh.SshConnector
import app.sshnell.ssh.StatsProbe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

private val network = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

object WidgetWork {
    private const val PERIODIC = "sshnell-monitor-periodic"

    fun schedulePeriodic(context: Context) {
        val req = PeriodicWorkRequestBuilder<StatsWorker>(15, TimeUnit.MINUTES).setConstraints(network).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.KEEP, req)
    }

    fun cancelPeriodic(context: Context) = WorkManager.getInstance(context).cancelUniqueWork(PERIODIC)

    fun refresh(context: Context, appWidgetId: Int, live: Boolean = false) {
        val req = OneTimeWorkRequestBuilder<StatsWorker>()
            .setInputData(workDataOf(StatsWorker.KEY_WIDGET to appWidgetId, StatsWorker.KEY_LIVE to live))
            .setConstraints(network)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork("sshnell-stats-$appWidgetId", ExistingWorkPolicy.REPLACE, req)
    }

    fun runCommand(context: Context, appWidgetId: Int, command: String) {
        val req = OneTimeWorkRequestBuilder<CommandWorker>()
            .setInputData(workDataOf(CommandWorker.KEY_WIDGET to appWidgetId, CommandWorker.KEY_COMMAND to command))
            .setConstraints(network)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork("sshnell-cmd-$appWidgetId", ExistingWorkPolicy.REPLACE, req)
    }
}

/** Fetches an htop-style snapshot for one monitor widget (or all of them) and redraws it. */
class StatsWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        SshnellApp.installBouncyCastle()
        val id = inputData.getInt(KEY_WIDGET, -1)
        val live = inputData.getBoolean(KEY_LIVE, false)
        val targets: List<GlanceId> = if (id == -1) {
            GlanceAppWidgetManager(applicationContext).getGlanceIds(MonitorWidget::class.java)
        } else listOfNotNull(glanceIdFor(applicationContext, id))
        targets.forEach { refreshOne(it, live) }
        return Result.success()
    }

    private suspend fun refreshOne(glanceId: GlanceId, live: Boolean) {
        val ctx = applicationContext
        val repo = Repository.get(ctx)
        val host = repo.host(readWidgetState(ctx, glanceId)[WidgetKeys.HOST_ID]) ?: return
        val rounds = if (live) LIVE_ROUNDS else 1
        if (live) {
            editWidgetState(ctx, glanceId) { it[WidgetKeys.LIVE_UNTIL] = System.currentTimeMillis() + LIVE_ROUNDS * LIVE_INTERVAL_MS + 5000 }
        }
        editWidgetState(ctx, glanceId) { it[WidgetKeys.BUSY_UNTIL] = System.currentTimeMillis() + 30_000 }
        MonitorWidget().update(ctx, glanceId)
        try {
            withContext(Dispatchers.IO) {
                val client = SshConnector.connect(repo, host, prompter = null)
                try {
                    repeat(rounds) { i ->
                        val r = SshConnector.exec(client, StatsProbe.COMMAND)
                        val stats = StatsProbe.parse(r.stdout)
                        editWidgetState(ctx, glanceId) {
                            it[WidgetKeys.STATS] = WidgetJson.encodeStats(stats)
                            it[WidgetKeys.UPDATED] = System.currentTimeMillis()
                            it[WidgetKeys.BUSY_UNTIL] = 0L
                            it.remove(WidgetKeys.ERROR)
                        }
                        MonitorWidget().update(ctx, glanceId)
                        if (i < rounds - 1) delay(LIVE_INTERVAL_MS)
                    }
                } finally {
                    runCatching { client.disconnect() }
                }
            }
        } catch (e: Exception) {
            editWidgetState(ctx, glanceId) {
                it[WidgetKeys.ERROR] = friendlyError(e)
                it[WidgetKeys.BUSY_UNTIL] = 0L
            }
        }
        editWidgetState(ctx, glanceId) { it[WidgetKeys.LIVE_UNTIL] = 0L; it[WidgetKeys.BUSY_UNTIL] = 0L }
        MonitorWidget().update(ctx, glanceId)
    }

    companion object {
        const val KEY_WIDGET = "widget"
        const val KEY_LIVE = "live"
        const val LIVE_ROUNDS = 20
        const val LIVE_INTERVAL_MS = 3000L
    }
}

/** Runs one quick command for a quick-command widget and stores the tail of its output. */
class CommandWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        SshnellApp.installBouncyCastle()
        val ctx = applicationContext
        val glanceId = glanceIdFor(ctx, inputData.getInt(KEY_WIDGET, -1)) ?: return Result.failure()
        val command = inputData.getString(KEY_COMMAND) ?: return Result.failure()
        val repo = Repository.get(ctx)
        val host = repo.host(readWidgetState(ctx, glanceId)[WidgetKeys.HOST_ID]) ?: return Result.failure()

        editWidgetState(ctx, glanceId) {
            it[WidgetKeys.LAST_COMMAND] = command
            it[WidgetKeys.BUSY_UNTIL] = System.currentTimeMillis() + 60_000
            it.remove(WidgetKeys.ERROR)
        }
        QuickCommandWidget().update(ctx, glanceId)
        try {
            val result = withContext(Dispatchers.IO) { SshConnector.runOnce(repo, host, command) }
            repo.recordCommand(command, host.id)
            val text = result.combined.trimEnd().lines().takeLast(14).joinToString("\n").ifBlank { "(no output)" }
            val status = result.exitStatus?.let { if (it == 0) "" else "\n[exit $it]" } ?: ""
            editWidgetState(ctx, glanceId) {
                it[WidgetKeys.OUTPUT] = text + status
                it[WidgetKeys.UPDATED] = System.currentTimeMillis()
            }
        } catch (e: Exception) {
            editWidgetState(ctx, glanceId) { it[WidgetKeys.ERROR] = friendlyError(e) }
        }
        editWidgetState(ctx, glanceId) { it[WidgetKeys.BUSY_UNTIL] = 0L }
        QuickCommandWidget().update(ctx, glanceId)
        return Result.success()
    }

    companion object {
        const val KEY_WIDGET = "widget"
        const val KEY_COMMAND = "command"
    }
}

private fun friendlyError(e: Exception): String {
    val m = e.message ?: e.javaClass.simpleName
    return if (m.contains("not trusted")) "Open SSHnell and connect to this host once to trust its key." else m.take(160)
}
