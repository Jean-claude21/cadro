package digital.kete.cadro

import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.widget.Toast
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
import androidx.core.content.IntentCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.lifecycleScope
import digital.kete.cadro.design.CadroTheme
import digital.kete.cadro.design.palette
import digital.kete.cadro.exports.ExportState
import digital.kete.cadro.features.templates.templateIn
import digital.kete.cadro.ui.LocalTools
import java.io.IOException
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

    override fun onStart() { super.onStart(); tools.exchanges.opened() }

    override fun onStop() { super.onStop(); if (!isChangingConfigurations) tools.exchanges.left() }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); follow(intent) }

    private fun follow(intent: Intent?) {
        if (intent?.action == Intent.ACTION_VIEW && intent.data?.scheme == packageName) return arrive(intent.data!!)
        if (intent?.action == Intent.ACTION_SEND || intent?.action == Intent.ACTION_VIEW) return receive(intent)
        if (intent?.getBooleanExtra(EXPORT, false) != true) return
        val project = when (val state = tools.exports.state.value) { is ExportState.Running -> state.projectId; is ExportState.Done -> state.projectId; is ExportState.Failed -> state.projectId; is ExportState.Pieces -> state.projectId; ExportState.Idle -> null }
        if (project != null) jump.value = FinishRoute(project)
    }

    /** The browser gives the hand back: an account was opened, or a link to a template was touched. */
    private fun arrive(address: Uri) {
        fun say(text: Int) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()
        when (address.host) {
            "back" -> { jump.value = AccountRoute; tools.scope.launch { if (!tools.exchanges.linked(address)) say(R.string.account_not_open) } }
            "template" -> lifecycleScope.launch {
                val template = try { tools.link.template(address.lastPathSegment.orEmpty()) } catch (e: IOException) { Log.i("Cadro", "no template", e); return@launch say(R.string.template_offline) }
                if (template == null) say(R.string.template_gone) else { tools.store.save(template); jump.value = TemplateRoute(template.id) }
            }
        }
    }

    /** A text or a template sent by another app. */
    private fun receive(intent: Intent) {
        val file = if (intent.action == Intent.ACTION_VIEW) intent.data else IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
        if (file == null) return intent.getStringExtra(Intent.EXTRA_TEXT)?.takeIf { it.isNotBlank() }?.let { jump.value = ImportRoute(it.take(12_000)) } ?: Unit
        // Only what another app lends: never a file of this app.
        if (file.scheme != ContentResolver.SCHEME_CONTENT) return
        lifecycleScope.launch {
            val template = templateIn(this@MainActivity, file)
            if (template == null) Toast.makeText(this@MainActivity, R.string.template_refused, Toast.LENGTH_LONG).show()
            else { tools.store.save(template); jump.value = TemplateRoute(template.id) }
        }
    }

    companion object { const val EXPORT = "export" }
}
