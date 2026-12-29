package digital.kete.cadro

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import digital.kete.cadro.camera.PhoneCamera
import digital.kete.cadro.camera.leaning
import digital.kete.cadro.domain.Edit
import digital.kete.cadro.domain.filming.Projects
import digital.kete.cadro.features.connect.Exchanges
import digital.kete.cadro.features.finish.Exports
import digital.kete.cadro.link.Link
import digital.kete.cadro.media.Exporter
import digital.kete.cadro.media.Gallery
import digital.kete.cadro.media.Importer
import digital.kete.cadro.media.Thumbs
import digital.kete.cadro.storage.MediaFiles
import digital.kete.cadro.storage.ProjectStore
import digital.kete.cadro.storage.SettingsStore
import digital.kete.cadro.vision.Vision
import digital.kete.cadro.voice.Speaker
import digital.kete.cadro.voice.Transcriber
import digital.kete.cadro.voice.Voice
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** The only place where tools are plugged in. */
class Tools(private val app: Application) {
    /** Work that must finish even when its screen is left. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val media = MediaFiles(File(app.filesDir, "media"))
    val store = ProjectStore.open(app, media)
    val settings = SettingsStore(app)
    val voice = Voice(app)
    val speaker = Speaker(app)
    val transcriber = Transcriber(app)
    val vision = Vision()
    val importer = Importer(app, media::create)
    val exporter = Exporter(app)
    val gallery = Gallery(app)
    val exports by lazy { Exports(app, this) }
    val link = Link(app, app.getString(R.string.server))
    val exchanges by lazy { Exchanges(app, this) }

    /** The store, plus the small picture of each new take. */
    val projects = object : Projects {
        override suspend fun get(id: String) = store.get(id)
        override suspend fun edit(id: String, vararg edits: Edit) = edits.forEach { if (it is Edit.AddTake) Thumbs.write(it.take) }.let { store.edit(id, *edits) }
    }

    /** How much the phone leans, while somebody collects it. */
    fun leaning() = leaning(app)
    fun camera() = PhoneCamera(app) { media.create("mp4") }.apply { withSound = canListen() }
    fun canFilm() = allowed(Manifest.permission.CAMERA)
    fun canListen() = allowed(Manifest.permission.RECORD_AUDIO)
    private fun allowed(permission: String) = ContextCompat.checkSelfPermission(app, permission) == PackageManager.PERMISSION_GRANTED
}

class CadroApp : Application() {
    val tools by lazy { Tools(this) }

    override fun onCreate() {
        super.onCreate()
        // The voice runs in its own process, which has nothing to tidy.
        if (applicationInfo.processName == processName()) tools.scope.launch { tools.store.clean() }
    }

    private fun processName() = if (Build.VERSION.SDK_INT >= 28) getProcessName() else File("/proc/self/cmdline").readText().trim('\u0000', ' ')
}
