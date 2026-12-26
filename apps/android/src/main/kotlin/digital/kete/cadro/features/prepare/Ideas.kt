package digital.kete.cadro.features.prepare

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import digital.kete.cadro.R
import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import digital.kete.cadro.design.Action
import digital.kete.cadro.design.Beside
import digital.kete.cadro.design.Field
import digital.kete.cadro.design.Foot
import digital.kete.cadro.design.Icon
import digital.kete.cadro.design.Line
import digital.kete.cadro.design.Look
import digital.kete.cadro.design.Medium
import digital.kete.cadro.design.Message
import digital.kete.cadro.design.Quiet
import digital.kete.cadro.design.Sheet
import digital.kete.cadro.design.SideBySide
import digital.kete.cadro.design.Tag
import digital.kete.cadro.design.TopLine
import digital.kete.cadro.design.Type
import digital.kete.cadro.domain.Idea
import digital.kete.cadro.domain.dictated
import digital.kete.cadro.media.VoiceTrack
import digital.kete.cadro.ui.LocalTools
import digital.kete.cadro.ui.Page
import digital.kete.cadro.ui.date
import digital.kete.cadro.ui.language
import kotlinx.coroutines.launch

private enum class Dictation { OFF, SPEAKING, WRITING }

/** Ideas wait here until they become videos. */
@Composable
fun Ideas(onBack: () -> Unit, onFilm: (Idea) -> Unit) {
    val tools = LocalTools.current
    val ideas by remember { tools.store.ideas }.collectAsStateWithLifecycle(null)
    var draft by rememberSaveable { mutableStateOf("") }
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    val list = ideas ?: return
    Page(Modifier.imePadding()) {
        TopLine(stringResource(R.string.ideas), onBack, stringResource(R.string.back))
        if (list.isEmpty()) Column(Modifier.weight(1f).padding(horizontal = 20.dp), Arrangement.Center) { Message(stringResource(R.string.ideas_empty), stringResource(R.string.ideas_empty_text)) }
        else LazyColumn(Modifier.weight(1f).padding(horizontal = 20.dp)) {
            items(list, { it.id }) { idea ->
                Column(Modifier.animateItem()) {
                    Beside(act = { Action(stringResource(R.string.ideas_film), { onFilm(idea) }, look = Look.SMALL) }) { place ->
                        Column(place.clip(Medium).clickable(role = Role.Button) { open = idea.id }.heightIn(min = 66.dp).padding(vertical = 10.dp), Arrangement.Center) {
                            Text(idea.text, style = Type.strong, maxLines = 3, overflow = TextOverflow.Ellipsis)
                            Quiet(date(idea.createdAt))
                        }
                    }
                    Line()
                }
            }
        }
        // Large letters and the keyboard leave little room: the buttons stay within reach.
        Foot(Modifier.verticalScroll(rememberScrollState())) {
            Field(draft, { draft = it }, stringResource(R.string.ideas_new), hint = stringResource(R.string.ideas_hint), maxLength = 2_000, lines = 2)
            Dictate { said -> draft = listOf(draft.trim(), said).filter { it.isNotEmpty() }.joinToString(" ") }
            Action(stringResource(R.string.ideas_keep), {
                val idea = Idea(text = draft.trim(), createdAt = System.currentTimeMillis())
                draft = ""
                tools.scope.launch { tools.store.save(idea) }
            }, Modifier.fillMaxWidth(), Look.PRIMARY, enabled = draft.isNotBlank())
        }
    }
    list.find { it.id == open }?.let { idea ->
        Sheet({ open = null }) {
            Field(idea.text, { if (it.isNotBlank()) tools.scope.launch { tools.store.save(idea.copy(text = it)) } }, stringResource(R.string.ideas_one), maxLength = 2_000, lines = 4)
            Column(Modifier.padding(top = 14.dp)) {
                SideBySide({ Action(stringResource(R.string.delete), { open = null; tools.scope.launch { tools.store.deleteIdea(idea.id) } }, it, icon = Icon.Trash) }) { Action(stringResource(R.string.ideas_film), { open = null; onFilm(idea) }, it, Look.PRIMARY) }
            }
        }
    }
}

/** Speaks instead of typing. The recording is erased once it is written down. */
@Composable
private fun Dictate(onSaid: (String) -> Unit) {
    val tools = LocalTools.current
    val context = LocalContext.current
    val language = language()
    var step by remember { mutableStateOf(Dictation.OFF) }
    var problem by remember { mutableStateOf<Int?>(null) }
    var track by remember { mutableStateOf<VoiceTrack?>(null) }
    fun begin() {
        problem = null
        val file = tools.media.create("m4a")
        try { track = VoiceTrack(context, file).also { it.start() }; step = Dictation.SPEAKING } catch (_: Exception) { file.delete(); track = null; problem = R.string.ideas_unheard }
    }
    fun end() {
        val spoken = track ?: return
        track = null
        step = Dictation.WRITING
        tools.scope.launch {
            val text = if (spoken.stop()) tools.transcriber.words(spoken.file.path, 0, LONGEST, language)?.let(::dictated).orEmpty() else ""
            spoken.file.delete()
            step = Dictation.OFF
            if (text.isEmpty()) problem = R.string.ideas_unheard else onSaid(text)
        }
    }
    LifecycleStartEffect(Unit) { onStopOrDispose { end() } }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) begin() else problem = R.string.narrate_no_mic }
    problem?.let { Tag(stringResource(it), warn = true, icon = Icon.Alert) }
    if (step == Dictation.WRITING) Quiet(stringResource(R.string.ideas_writing), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
    else Action(
        stringResource(if (step == Dictation.SPEAKING) R.string.ideas_stop else R.string.ideas_say),
        { if (step == Dictation.SPEAKING) end() else if (tools.canListen()) begin() else ask.launch(Manifest.permission.RECORD_AUDIO) }, Modifier.fillMaxWidth(), if (step == Dictation.SPEAKING) Look.BAD else Look.PLAIN, Icon.Mic,
    )
}

private const val LONGEST = 5 * 60_000L
