package digital.kete.cadro.exports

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
import digital.kete.cadro.domain.Dress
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
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface ExportState {
    data object Idle : ExportState
    data class Running(val projectId: String, val percent: Int, val at: Int = 1, val of: Int = 1, val queue: Queue? = null) : ExportState
    data class Done(val projectId: String, val export: Export) : ExportState
    /** Every section in its own file, for another editor. */
    data class Pieces(val projectId: String, val count: Int) : ExportState
    data class Failed(val projectId: String, val withTexts: Boolean, val space: Boolean) : ExportState
}

/** Several videos asked together: which ones, and how many are over. */
data class Queue(val ids: List<String>, val over: Int)

/** Makes one video at a time. It goes on when the screen, or the app, is left. */
class Exports(private val context: Context, private val tools: Tools) {
    private val _state = MutableStateFlow<ExportState>(ExportState.Idle)
    val state: StateFlow<ExportState> = _state
    private var job: Job? = null

    private val _missed = MutableStateFlow<Set<String>>(emptySet())
    /** Videos of the last series that did not come out. */
    val missed: StateFlow<Set<String>> = _missed

    /** Several videos, one after the other. One that fails does not stop the next ones. */
    fun startAll(projects: List<Project>) {
        if (job?.isActive == true || projects.isEmpty()) return
        val ids = projects.map { it.id }
        _missed.value = emptySet()
        _state.value = ExportState.Running(ids[0], 0, queue = Queue(ids, 0))
        serve()
        job = tools.scope.launch {
            var last: ExportState = ExportState.Idle
            try {
                projects.forEachIndexed { i, project ->
                    val end = make(project, project.showTexts, emptySet(), Queue(ids, i))
                    if (end is ExportState.Done) last = end else { _missed.update { it + project.id }; if (last !is ExportState.Done) last = end }
                }
                _state.value = last
            } catch (e: CancellationException) { _state.value = ExportState.Idle; throw e }
        }
    }

    /** One plain file per section: its picture and its own sound, without texts, music or transition. */
    fun startPieces(project: Project) {
        if (job?.isActive == true) return
        val pieces = project.filled
        val alone = pieces.map { Timeline.of(project.copy(sections = listOf(it), sounds = emptyList(), dress = Dress()), false) }
        _state.value = ExportState.Running(project.id, 0, 1, pieces.size)
        serve()
        job = tools.scope.launch {
            val draft = File(context.cacheDir, "export.mp4")
            try {
                if (tools.media.free() < alone.sumOf { tools.exporter.bytesFor(it) }) { _state.value = ExportState.Failed(project.id, false, true); return@launch }
                alone.forEachIndexed { i, timeline ->
                    tools.exporter.export(timeline, draft) { percent -> _state.value = ExportState.Running(project.id, (i * 100 + percent) / alone.size, i + 1, alone.size) }
                    tools.gallery.save(draft, "%s - %02d - %s".format(project.title.take(40), i + 1, pieces[i].name))
                }
                _state.value = ExportState.Pieces(project.id, pieces.size)
            } catch (e: CancellationException) { _state.value = ExportState.Idle; throw e } catch (e: Exception) {
                Log.e("Cadro", "export of the sections failed", e)
                _state.value = ExportState.Failed(project.id, false, tools.media.free() < SCARCE)
            } finally { draft.delete() }
        }
    }

    private fun serve() = runCatching { ContextCompat.startForegroundService(context, Intent(context, ExportService::class.java)) }.onFailure { Log.w("Cadro", "export without a service", it) }

    /** One file per version, one after the other. What is finished stays, whatever happens to the rest. */
    fun start(project: Project, withTexts: Boolean, without: Set<String> = emptySet()) {
        if (job?.isActive == true) return
        _state.value = ExportState.Running(project.id, 0)
        serve()
        job = tools.scope.launch {
            try { _state.value = make(project, withTexts, without, null) } catch (e: CancellationException) { _state.value = ExportState.Idle; throw e }
        }
    }

    /** Makes the files of one video, and says how it ended. */
    private suspend fun make(project: Project, withTexts: Boolean, without: Set<String>, queue: Queue?): ExportState {
        val versions = if (project.varies) project.versions(without) else listOf(Version(null, null, project.version()))
        val timelines = versions.map { Timeline.of(it.project, withTexts) }
        // Checked before, never discovered halfway.
        if (timelines.isEmpty() || tools.media.free() < timelines.sumOf { tools.exporter.bytesFor(it) }) return ExportState.Failed(project.id, withTexts, timelines.isNotEmpty())
        val draft = File(context.cacheDir, "export.mp4")
        val made = mutableListOf<Export>()
        val brand = tools.store.brand(project.brandId)?.name
        try {
            timelines.forEachIndexed { i, timeline ->
                fun tell(percent: Int) { _state.value = ExportState.Running(project.id, (i * 100 + percent) / timelines.size, i + 1, timelines.size, queue) }
                tell(0)
                tools.exporter.export(timeline, draft, ::tell)
                val name = listOfNotNull(versions[i].start?.name, versions[i].end?.name).joinToString(", ")
                val title = project.fileName(brand, if (name.isEmpty()) "" else "${i + 1} - $name")
                made += Export(tools.gallery.save(draft, title).toString(), System.currentTimeMillis(), timeline.lengthMs, withTexts, name)
            }
            return ExportState.Done(project.id, made.first())
        } catch (e: CancellationException) { throw e } catch (e: Exception) {
            Log.e("Cadro", "export failed", e)
            return ExportState.Failed(project.id, withTexts, tools.media.free() < SCARCE)
        } finally {
            draft.delete()
            withContext(NonCancellable) { if (made.isNotEmpty()) tools.store.edit(project.id, Edit.Exported(made.first(), made.drop(1))) }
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
        if (end is ExportState.Done || end is ExportState.Pieces) show(OVER, notice(getString(R.string.notice_done), null)) else if (end is ExportState.Failed) show(OVER, notice(getString(R.string.notice_failed), null))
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
