package digital.kete.cadro

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.lifecycleScope
import digital.kete.cadro.design.CadroTheme
import digital.kete.cadro.design.palette
import digital.kete.cadro.features.finish.ExportState
import digital.kete.cadro.ui.LocalTools
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {
    private var welcomed by mutableStateOf<Boolean?>(null)
    /** Where to go at once: a notification was touched, or filming was cut. */
    private val jump = MutableStateFlow<Any?>(null)
    private val tools get() = (application as CadroApp).tools

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen().setKeepOnScreenCondition { welcomed == null }
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        lifecycleScope.launch {
            val settings = tools.settings.get()
            // The app was closed in the middle of a take: say what is kept and what is not.
            val cut = settings.filming.split("/")
            if (cut.size == 2 && savedInstanceState == null) {
                tools.settings.change { it.copy(filming = "") }
                if (tools.store.get(cut[0]) != null) jump.value = FilmRoute(cut[0], cut[1], interrupted = true)
            }
            welcomed = settings.welcomed
        }
        if (savedInstanceState == null) follow(intent)
        setContent {
            CompositionLocalProvider(LocalTools provides tools) {
                CadroTheme { Box(Modifier.fillMaxSize().background(palette.panel)) { welcomed?.let { Navigation(it, jump) } } }
            }
        }
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); follow(intent) }

    private fun follow(intent: Intent?) {
        if (intent?.getBooleanExtra(EXPORT, false) != true) return
        val project = when (val state = tools.exports.state.value) { is ExportState.Running -> state.projectId; is ExportState.Done -> state.projectId; is ExportState.Failed -> state.projectId; ExportState.Idle -> null }
        if (project != null) jump.value = FinishRoute(project)
    }

    companion object { const val EXPORT = "export" }
}
