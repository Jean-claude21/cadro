package digital.kete.cadro.features.finish

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import digital.kete.cadro.CadroApp
import digital.kete.cadro.MainActivity
import digital.kete.cadro.R
import digital.kete.cadro.Tools
import digital.kete.cadro.domain.Edit
import digital.kete.cadro.domain.Export
import digital.kete.cadro.domain.Project
import digital.kete.cadro.domain.Timeline
import digital.kete.cadro.domain.Version
import digital.kete.cadro.domain.fileName
import digital.kete.cadro.domain.varies
import digital.kete.cadro.domain.version
import digital.kete.cadro.domain.versions
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface ExportState {
    data object Idle : ExportState
    data class Running(val projectId: String, val percent: Int, val at: Int = 1, val of: Int = 1) : ExportState
    data class Done(val projectId: String, val export: Export) : ExportState
    data class Failed(val projectId: String, val withTexts: Boolean, val space: Boolean) : ExportState
}

/** Makes one video at a time. It goes on when the screen, or the app, is left. */
class Exports(private val context: Context, private val tools: Tools) {
    private val _state = MutableStateFlow<ExportState>(ExportState.Idle)
    val state: StateFlow<ExportState> = _state
    private var job: Job? = null

    /** One file per version, one after the other. What is finished stays, whatever happens to the rest. */
    fun start(project: Project, withTexts: Boolean, without: Set<String> = emptySet()) {
        if (job?.isActive == true) return
        val versions = if (project.varies) project.versions(without) else listOf(Version(null, null, project.version()))
        val timelines = versions.map { Timeline.of(it.project, withTexts) }
        if (timelines.isEmpty()) return
        // Checked before, never discovered halfway.
        if (tools.media.free() < timelines.sumOf { tools.exporter.bytesFor(it) }) { _state.value = ExportState.Failed(project.id, withTexts, true); return }
        _state.value = ExportState.Running(project.id, 0, 1, timelines.size)
        runCatching { ContextCompat.startForegroundService(context, Intent(context, ExportService::class.java)) }.onFailure { Log.w("Cadro", "export without a service", it) }
        job = tools.scope.launch {
            val draft = File(context.cacheDir, "export.mp4")
            val made = mutableListOf<Export>()
            val brand = tools.store.brand(project.brandId)?.name
            suspend fun keep() = withContext(NonCancellable) { if (made.isNotEmpty()) tools.store.edit(project.id, Edit.Exported(made.first(), made.drop(1))) }
            try {
                timelines.forEachIndexed { i, timeline ->
                    fun tell(percent: Int) { _state.value = ExportState.Running(project.id, (i * 100 + percent) / timelines.size, i + 1, timelines.size) }
                    tell(0)
                    tools.exporter.export(timeline, draft, ::tell)
                    val name = listOfNotNull(versions[i].start?.name, versions[i].end?.name).joinToString(", ")
                    val title = project.fileName(brand, if (name.isEmpty()) "" else "${i + 1} - $name")
                    made += Export(tools.gallery.save(draft, title).toString(), System.currentTimeMillis(), timeline.lengthMs, withTexts, name)
                }
                keep()
                _state.value = ExportState.Done(project.id, made.first())
            } catch (e: CancellationException) { keep(); _state.value = ExportState.Idle; throw e } catch (e: Exception) {
                Log.e("Cadro", "export failed", e)
                keep()
                _state.value = ExportState.Failed(project.id, withTexts, tools.media.free() < SCARCE)
            } finally { draft.delete() }
        }
    }

    fun cancel() { job?.cancel() }

    private companion object { const val SCARCE = 60L * 1024 * 1024 }
}

/** Keeps the phone from stopping an export, and says when it is over. */
class ExportService : Service() {
    private val exports get() = (application as CadroApp).tools.exports
    private val notices by lazy { getSystemService(NotificationManager::class.java) }
    private var watching = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        notices.createNotificationChannel(NotificationChannel(CHANNEL, getString(R.string.notice_channel), NotificationManager.IMPORTANCE_DEFAULT).apply { setSound(null, null) })
        val notice = notice(getString(R.string.exporting_title), 0)
        // Asked directly: ServiceCompat drops the media processing type, and Android 15 then stops the app.
        if (Build.VERSION.SDK_INT >= 35) startForeground(WORKING, notice, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING)
        else if (Build.VERSION.SDK_INT >= 29) startForeground(WORKING, notice, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        else startForeground(WORKING, notice)
        if (!watching) { watching = true; (application as CadroApp).tools.scope.launch { watch() } }
        return START_NOT_STICKY
    }

    private suspend fun watch() {
        var shown = -1
        exports.state.takeWhile { it is ExportState.Running }.collect { state ->
            val percent = (state as ExportState.Running).percent
            if (percent - shown >= 5) { shown = percent; show(WORKING, notice(getString(R.string.exporting_title), percent)) }
        }
        stopForeground(STOP_FOREGROUND_REMOVE)
        val end = exports.state.value
        if (end is ExportState.Done) show(OVER, notice(getString(R.string.notice_done), null)) else if (end is ExportState.Failed) show(OVER, notice(getString(R.string.notice_failed), null))
        stopSelf()
    }

    override fun onTimeout(startId: Int, fgsType: Int) { exports.cancel(); stopSelf() }

    private fun show(id: Int, notice: Notification) {
        if (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) notices.notify(id, notice)
    }

    private fun notice(title: String, percent: Int?): Notification {
        val open = Intent(this, MainActivity::class.java).setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP).putExtra(MainActivity.EXPORT, true)
        return NotificationCompat.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_notice).setContentTitle(title).setAutoCancel(true).setOnlyAlertOnce(true)
            .setContentIntent(PendingIntent.getActivity(this, 0, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            .apply { if (percent != null) setProgress(100, percent, percent == 0).setOngoing(true) }.build()
    }

    private companion object { const val CHANNEL = "export"; const val WORKING = 1; const val OVER = 2 }
}
