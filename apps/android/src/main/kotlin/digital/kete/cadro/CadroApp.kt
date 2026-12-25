package digital.kete.cadro

import android.app.Application
import digital.kete.cadro.storage.MediaFiles
import digital.kete.cadro.storage.ProjectStore
import digital.kete.cadro.storage.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.io.File

/** The only place where tools are plugged in. */
class Tools(app: Application) {
    /** Work that must finish even when its screen is left. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val media = MediaFiles(File(app.filesDir, "media"))
    val store = ProjectStore.open(app, media)
    val settings = SettingsStore(app)
}

class CadroApp : Application() {
    val tools by lazy { Tools(this) }
}
