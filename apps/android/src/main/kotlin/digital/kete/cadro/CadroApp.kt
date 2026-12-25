package digital.kete.cadro

import android.app.Application
import android.os.Build
import digital.kete.cadro.storage.MediaFiles
import digital.kete.cadro.storage.ProjectStore
import digital.kete.cadro.storage.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File

/** The only place where tools are plugged in. */
class Tools(private val app: Application) {
    /** Work that must finish even when its screen is left. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val media = MediaFiles(File(app.filesDir, "media"))
    val store = ProjectStore.open(app, media)
    val settings = SettingsStore(app)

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
