package digital.kete.cadro.features.texts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import digital.kete.cadro.R
import digital.kete.cadro.Tools
import digital.kete.cadro.design.Action
import digital.kete.cadro.design.Choice
import digital.kete.cadro.design.Field
import digital.kete.cadro.design.Figure
import digital.kete.cadro.design.Foot
import digital.kete.cadro.design.Heading
import digital.kete.cadro.design.Icon
import digital.kete.cadro.design.Item
import digital.kete.cadro.design.Look
import digital.kete.cadro.design.Message
import digital.kete.cadro.design.Quiet
import digital.kete.cadro.design.Tag
import digital.kete.cadro.design.Toggle
import digital.kete.cadro.design.TopLine
import digital.kete.cadro.design.palette
import digital.kete.cadro.domain.Caption
import digital.kete.cadro.domain.CaptionMotion
import digital.kete.cadro.domain.Edit
import digital.kete.cadro.domain.Project
import digital.kete.cadro.domain.SoundRole
import digital.kete.cadro.domain.TakeKind
import digital.kete.cadro.domain.captions
import digital.kete.cadro.ui.LocalTools
import digital.kete.cadro.ui.Page
import digital.kete.cadro.ui.clock
import digital.kete.cadro.ui.edit
import digital.kete.cadro.ui.language
import digital.kete.cadro.ui.project
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

internal data class Writing(val percent: Int? = null, val failed: Boolean = false)

/** Something that speaks: the story told afterwards, or each take with sound. */
private data class Speaking(val id: String, val name: String, val lines: List<Caption>?, val take: String?)

private fun Project.speaking(voice: String): List<Speaking> {
    val story = sound(SoundRole.VOICE)
    if (story != null) return listOf(Speaking(story.id, voice, story.captions, null))
    return filled.filter { it.take!!.hasSound && !it.muted && it.take!!.kind != TakeKind.PICTURE }.map { Speaking(it.id, it.name, it.take!!.captions, it.take!!.id) }
}

internal class CaptionsModel(private val tools: Tools, private val id: String) : ViewModel() {
    private val _state = MutableStateFlow(Writing())
    val state: StateFlow<Writing> = _state
    private var job: Job? = null

    fun write(language: String) {
        if (job?.isActive == true) return
        job = viewModelScope.launch {
            val project = tools.store.get(id) ?: return@launch
            _state.value = Writing(0)
            val story = project.sound(SoundRole.VOICE)
            val takes = project.filled.mapNotNull { s -> s.take!!.takeIf { it.hasSound && !s.muted && it.kind != TakeKind.PICTURE }?.let { s.id to it } }
            val count = if (story != null) 1 else takes.size
            var failed = false
            fun tell(at: Int, percent: Int) { _state.value = Writing((at * 100 + percent) / count.coerceAtLeast(1)) }
            if (story != null) tools.transcriber.words(story.file, story.fromMs, story.lengthMs, language) { tell(0, it) }?.let { tools.store.edit(id, Edit.PutVoiceCaptions(story.id, captions(it, story.fromMs))) } ?: run { failed = true }
            else takes.forEachIndexed { i, (section, take) ->
                // Everything that could be shown later is listened to, not only what is kept today.
                tools.transcriber.words(take.file, 0, take.lengthMs, language) { tell(i, it) }?.let { tools.store.edit(id, Edit.PutCaptions(section, take.id, captions(it))) } ?: run { failed = true }
            }
            _state.value = Writing(failed = failed)
        }
    }

    fun stop() { job?.cancel(); _state.value = Writing() }
}

/** What is said, written by the phone and corrected by the person. */
@Composable
fun CaptionsPage(id: String, onBack: () -> Unit, onPlay: () -> Unit) {
    val tools = LocalTools.current
    val model = viewModel { CaptionsModel(tools, id) }
    val state by model.state.collectAsStateWithLifecycle()
    val project = project(id).value ?: return
    val own = language()
    var language by rememberSaveable { mutableStateOf(own) }
    val parts = project.speaking(stringResource(R.string.sound_your_voice))
    val written = parts.any { it.lines != null }
    val missing = parts.any { it.lines == null }
    Page(Modifier.imePadding()) {
        TopLine(stringResource(R.string.captions), onBack, stringResource(R.string.back))
        if (!written) Column(Modifier.weight(1f).padding(horizontal = 20.dp), Arrangement.Center) {
            Message(stringResource(if (parts.isEmpty()) R.string.captions_none else R.string.captions_title), stringResource(if (parts.isEmpty()) R.string.captions_none_text else R.string.captions_text))
        } else LazyColumn(Modifier.weight(1f).padding(horizontal = 20.dp)) {
            item {
                stringResource(R.string.captions_show).let { label -> Item(label, detail = stringResource(R.string.captions_show_text), trail = { Toggle(project.showCaptions, label, { tools.edit(id, Edit.ShowCaptions(it)) }) }) }
                if (project.showCaptions) {
                    Choice(listOf(CaptionMotion.LINE to stringResource(R.string.captions_line_whole), CaptionMotion.WORD to stringResource(R.string.captions_word), CaptionMotion.REVEAL to stringResource(R.string.captions_reveal)), project.captionMotion, { tools.edit(id, Edit.MoveCaptions(it)) })
                    Quiet(stringResource(when (project.captionMotion) { CaptionMotion.LINE -> R.string.captions_line_text; CaptionMotion.WORD -> R.string.captions_word_text; CaptionMotion.REVEAL -> R.string.captions_reveal_text }), Modifier.padding(top = 6.dp))
                }
            }
            parts.forEach { part ->
                item(part.id) { Heading(part.name); if (part.lines?.isEmpty() == true) Quiet(stringResource(R.string.captions_silent)) }
                itemsIndexed(part.lines.orEmpty(), { i, _ -> "${part.id}-${part.take}-$i" }) { i, line ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                        Figure(clock(line.fromMs), Modifier.widthIn(min = 38.dp), palette.text2)
                        Field(line.text, { text ->
                            // Read again: another line may have changed since this one was drawn.
                            val lines = part.lines!!.mapIndexed { n, old -> if (n == i) old.copy(text = text) else old }
                            tools.edit(id, if (part.take != null) Edit.PutCaptions(part.id, part.take, lines) else Edit.PutVoiceCaptions(part.id, lines))
                        }, stringResource(R.string.captions_line, clock(line.fromMs)), Modifier.weight(1f), stringResource(R.string.captions_empty), showLabel = false)
                    }
                }
            }
        }
        if (parts.isNotEmpty()) Foot {
            if (state.failed) Tag(stringResource(R.string.captions_failed), warn = true, icon = Icon.Alert)
            val percent = state.percent
            if (percent != null) {
                Quiet(stringResource(R.string.captions_writing, percent), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                Action(stringResource(R.string.cancel), model::stop, Modifier.fillMaxWidth())
            } else {
                if (missing) Choice(listOf("fr" to stringResource(R.string.captions_french), "en" to stringResource(R.string.captions_english)), language, { language = it })
                if (missing) Action(stringResource(if (written) R.string.captions_rest else R.string.captions_write), { model.write(language) }, Modifier.fillMaxWidth(), Look.PRIMARY, Icon.Mic)
                else Action(stringResource(R.string.texts_play), onPlay, Modifier.fillMaxWidth(), Look.PRIMARY, Icon.Play)
            }
        }
    }
}
