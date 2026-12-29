package digital.kete.cadro.features.sound

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import digital.kete.cadro.R
import digital.kete.cadro.design.Action
import digital.kete.cadro.design.Beside
import digital.kete.cadro.design.Figure
import digital.kete.cadro.design.Foot
import digital.kete.cadro.design.Icon
import digital.kete.cadro.design.IconAction
import digital.kete.cadro.design.Item
import digital.kete.cadro.design.Line
import digital.kete.cadro.design.Look
import digital.kete.cadro.design.PartPicker
import digital.kete.cadro.design.Quiet
import digital.kete.cadro.design.Range
import digital.kete.cadro.design.SideBySide
import digital.kete.cadro.design.Toggle
import digital.kete.cadro.design.TopLine
import digital.kete.cadro.design.Type
import digital.kete.cadro.design.Wave
import digital.kete.cadro.domain.Beats
import digital.kete.cadro.domain.Edit
import digital.kete.cadro.domain.Project
import digital.kete.cadro.domain.SECOND
import digital.kete.cadro.domain.Sound
import digital.kete.cadro.domain.SoundRole
import digital.kete.cadro.domain.Timeline
import digital.kete.cadro.domain.apply
import digital.kete.cadro.domain.beats
import digital.kete.cadro.domain.onBeat
import digital.kete.cadro.domain.varies
import digital.kete.cadro.domain.version
import digital.kete.cadro.media.Levels
import digital.kete.cadro.media.rememberProjectPlayer
import digital.kete.cadro.ui.LocalTools
import digital.kete.cadro.ui.Page
import digital.kete.cadro.ui.clock
import digital.kete.cadro.ui.edit
import digital.kete.cadro.ui.long
import digital.kete.cadro.ui.project
import digital.kete.cadro.ui.short
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

/** The person's own track: which part, how loud. Nothing changes in the video until it is kept. */
@Composable
fun Music(id: String, onBack: () -> Unit) {
    val tools = LocalTools.current
    val project = project(id).value ?: return
    val saved = project.sound(SoundRole.MUSIC)
    // Kept as text so that it survives the app being closed by the phone.
    var draft by rememberSaveable { mutableStateOf(saved?.let(Json::encodeToString)) }
    val sound = remember(draft) { draft?.let { Json.decodeFromString<Sound>(it) } }
    fun change(next: Sound) { draft = Json.encodeToString(next) }
    var reading by remember { mutableStateOf(false) }
    var unread by rememberSaveable { mutableStateOf(false) }
    var asked by rememberSaveable { mutableStateOf(false) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) { if (draft == null) onBack() } else tools.scope.launch {
            reading = true
            val music = tools.importer.music(uri)
            unread = music == null
            // The settings already chosen stay when only the track changes.
            if (music != null) change(sound?.let { music.copy(volume = it.volume, lowerUnderVoice = it.lowerUnderVoice, fadeOut = it.fadeOut) } ?: music)
            reading = false
        }
    }
    val choose = { pick.launch(arrayOf("audio/*", "application/ogg")) }
    LaunchedEffect(Unit) { if (!asked && draft == null) { asked = true; choose() } }

    Page {
        TopLine(stringResource(R.string.sound_your_music), onBack, stringResource(R.string.back)) {
            if (saved != null) IconAction(Icon.Trash, stringResource(R.string.music_remove), { tools.edit(id, Edit.RemoveSound(SoundRole.MUSIC)); onBack() })
        }
        if (sound == null) return@Page Column(Modifier.weight(1f).fillMaxWidth().padding(20.dp), Arrangement.spacedBy(12.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
            Quiet(stringResource(if (reading) R.string.media_reading else if (unread) R.string.music_unread else R.string.sound_add_music_text))
            if (!reading) Action(stringResource(R.string.music_pick), choose, icon = Icon.Note)
        }
        val player = rememberProjectPlayer()
        val timeline = remember(project, sound) { Timeline.of(project.version().apply(Edit.PutSound(sound))) }
        var listening by remember { mutableStateOf(false) }
        LaunchedEffect(timeline, listening) { if (listening) { player.show(timeline); player.play() } else player.pause() }
        LaunchedEffect(player.ended) { if (player.ended) listening = false }
        val levels = levels(sound.file)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 16.dp)) {
            Beside(act = { Action(stringResource(R.string.replace), choose, look = Look.SMALL, enabled = !reading) }) { Item(sound.name.ifEmpty { stringResource(R.string.sound_music) }, it, detail = clock(sound.lengthMs), icon = Icon.Note, minHeight = 0.dp) }
            if (unread) Quiet(stringResource(R.string.music_unread))
            Text(stringResource(R.string.music_part), Modifier.padding(top = 12.dp, bottom = 8.dp), style = Type.strong)
            var from by remember(sound.id, sound.fromMs) { mutableStateOf(sound.fromMs) }
            PartPicker(sound.lengthMs, from, minOf(project.filledMs, sound.lengthMs), { from = it }, { change(sound.copy(fromMs = from)) }, stringResource(R.string.music_start), clock(from)) { Wave(levels, bars = 90) }
            Volume(sound.volume, sound.id) { change(sound.copy(volume = it)) }
            Item(stringResource(R.string.music_lower), trail = { Toggle(sound.lowerUnderVoice, stringResource(R.string.music_lower), { change(sound.copy(lowerUnderVoice = it)) }) })
            Line()
            Item(stringResource(R.string.music_fade), trail = { Toggle(sound.fadeOut, stringResource(R.string.music_fade), { change(sound.copy(fadeOut = it)) }) })
            if (!project.varies) OnTheBeat(project, sound)
            Quiet(stringResource(R.string.music_protected), Modifier.padding(top = 12.dp))
        }
        Foot {
            SideBySide({
                Action(stringResource(if (listening) R.string.pause else R.string.sound_listen), { listening = !listening }, it, icon = if (listening) Icon.Pause else Icon.Play)
            }) { Action(stringResource(R.string.keep), { tools.edit(id, Edit.PutSound(sound)); onBack() }, it, Look.PRIMARY) }
        }
    }
}

@Composable
internal fun Volume(value: Int, key: Any, onChange: (Int) -> Unit) = Column(Modifier.padding(top = 18.dp)) {
    var now by remember(key, value) { mutableStateOf(value) }
    val label = stringResource(R.string.volume)
    Text(label, style = Type.label)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        val text = stringResource(R.string.percent, now)
        Range(now.toFloat(), { now = it.toInt() }, label, Modifier.weight(1f), spoken = text) { onChange(now) }
        Figure(text)
    }
}

/** Offers to put the cuts on the music. Without a clear pulse it says nothing. */
@Composable
private fun OnTheBeat(project: Project, sound: Sound) {
    val tools = LocalTools.current
    var done by rememberSaveable { mutableStateOf(false) }
    val pulse by produceState<Beats?>(null, sound.file, sound.fromMs, project.filledMs / (10 * SECOND)) {
        value = withContext(Dispatchers.Default) {
            val from = (sound.fromMs / PULSE_MS).toInt()
            // The part that is heard, and enough around it to be sure.
            val heard = Levels.of(sound.file, PULSE_MS).drop(from).take((maxOf(project.filledMs, 30 * SECOND) / PULSE_MS).toInt())
            beats(heard, PULSE_MS)?.let { it.copy(firstMs = it.firstMs + from * PULSE_MS) }
        }
    }
    val beats = pulse ?: return
    val plan = remember(project, sound, beats) { project.onBeat(sound, beats) }
    val label = stringResource(R.string.beat)
    Line()
    if (plan == null) Item(label, detail = stringResource(R.string.beat_done), trail = if (done) ({ Action(stringResource(R.string.cancel), { done = false; tools.scope.launch { tools.store.undo(project.id) } }, look = Look.SMALL) }) else null)
    else Item(
        label, detail = pluralStringResource(R.plurals.beat_plan, plan.moved, plan.moved, short(plan.mostMs), long(project.sections.sumOf { it.lengthMs }), long(plan.lengthMs)),
        trail = { Action(stringResource(R.string.beat_apply), { done = true; tools.scope.launch { tools.store.edit(project.id, Edit.PutSound(sound), *plan.edits.toTypedArray()) } }, look = Look.SMALL) },
    )
}

private const val PULSE_MS = 10L
