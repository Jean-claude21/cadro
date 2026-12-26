package digital.kete.cadro.features.settings

import android.content.ActivityNotFoundException
import android.content.Intent
import android.widget.Toast
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import digital.kete.cadro.R
import digital.kete.cadro.design.Choice
import digital.kete.cadro.design.Heading
import digital.kete.cadro.design.Item
import digital.kete.cadro.design.Line
import digital.kete.cadro.design.Toggle
import digital.kete.cadro.design.TopLine
import digital.kete.cadro.design.Type
import digital.kete.cadro.domain.SECOND
import digital.kete.cadro.ui.GuideSheet
import digital.kete.cadro.ui.LocalTools
import digital.kete.cadro.ui.Page
import digital.kete.cadro.ui.language
import digital.kete.cadro.ui.short
import kotlinx.coroutines.launch
import digital.kete.cadro.storage.Settings as Values

enum class Legal(val title: Int, val body: Int) {
    TERMS(R.string.settings_terms, R.string.legal_terms_body),
    PRIVACY(R.string.settings_privacy, R.string.legal_privacy_body),
    LICENCES(R.string.settings_licences, R.string.legal_licences_body),
}

/** Changes the language of the app; Android remembers it and redraws the screen. */
fun speak(language: String) = AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(language))

@Composable
fun SettingsPage(onAccount: () -> Unit, onTryVoice: () -> Unit, onRead: (Legal) -> Unit) {
    val tools = LocalTools.current
    val context = LocalContext.current
    val s by tools.settings.settings.collectAsStateWithLifecycle(null)
    val now = s ?: return
    fun change(how: (Values) -> Values) { tools.scope.launch { tools.settings.change(how) } }
    var guiding by rememberSaveable { mutableStateOf(false) }
    if (guiding) GuideSheet { guiding = false }
    Column(Modifier.fillMaxSize()) {
        TopLine(stringResource(R.string.settings_title))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp, 8.dp)) {
            Heading(stringResource(R.string.settings_filming), first = true)
            stringResource(R.string.settings_voice).let { Item(it, trail = { Toggle(now.voice, it, { on -> change { v -> v.copy(voice = on) } }) }) }
            Line()
            Item(stringResource(R.string.settings_try_voice), onClick = onTryVoice)
            Line()
            Item(stringResource(R.string.settings_guide), detail = stringResource(if (now.guide) R.string.settings_guide_on else R.string.settings_guide_off), onClick = { guiding = true })
            Line()
            stringResource(R.string.settings_signal).let { Item(it, trail = { Toggle(now.endSignal, it, { on -> change { v -> v.copy(endSignal = on) } }) }) }
            Line()
            Pick(R.string.settings_countdown, listOf(3, 5, 10), now.countdown) { change { v -> v.copy(countdown = it) } }
            Line()
            Pick(R.string.settings_new_section, listOf(3, 5, 8, 10), now.newSection) { change { v -> v.copy(newSection = it) } }
            Heading(stringResource(R.string.settings_app))
            val linked by tools.link.linked.collectAsStateWithLifecycle()
            Item(stringResource(R.string.account), detail = linked?.let { it.email.ifEmpty { stringResource(R.string.account_open) } } ?: stringResource(R.string.account_none), onClick = onAccount)
            Line()
            Item(stringResource(R.string.settings_language), trail = { Choice(listOf("fr" to "FR", "en" to "EN"), language(), ::speak, Modifier.width(112.dp)) })
            Legal.entries.forEach { page -> Line(); Item(stringResource(page.title), onClick = { onRead(page) }, minHeight = 52.dp, bold = false) }
            Line()
            val noMail = stringResource(R.string.settings_no_mail)
            Item(stringResource(R.string.settings_contact), minHeight = 52.dp, bold = false, onClick = {
                try { context.startActivity(Intent(Intent.ACTION_SENDTO, "mailto:contact@kete.digital".toUri())) }
                catch (_: ActivityNotFoundException) { Toast.makeText(context, noMail, Toast.LENGTH_LONG).show() }
            })
        }
    }
}

@Composable
private fun Pick(label: Int, seconds: List<Int>, now: Int, onChange: (Int) -> Unit) = Column(Modifier.padding(vertical = 12.dp)) {
    Text(stringResource(label), Modifier.padding(bottom = 8.dp), style = Type.strong)
    Choice(seconds.map { it to short(it * SECOND) }, now, onChange)
}

@Composable
fun LegalPage(page: Legal, onBack: () -> Unit) = Page {
    TopLine(stringResource(page.title), onBack, stringResource(R.string.back))
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp, 8.dp, 20.dp, 24.dp)) {
        // A block starts with its heading when it has more than one line.
        stringResource(page.body).split("\n\n").forEach { block ->
            val lines = block.split("\n", limit = 2)
            if (lines.size == 2) Heading(lines[0])
            Text(lines.last(), Modifier.padding(top = if (lines.size == 1) 12.dp else 0.dp))
        }
    }
}
