package digital.kete.cadro.features.sound

import android.Manifest
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import digital.kete.cadro.R
import digital.kete.cadro.design.Action
import digital.kete.cadro.design.Figure
import digital.kete.cadro.design.Foot
import digital.kete.cadro.design.Icon
import digital.kete.cadro.design.IconAction
import digital.kete.cadro.design.Item
import digital.kete.cadro.design.Look
import digital.kete.cadro.design.Medium
import digital.kete.cadro.design.Quiet
import digital.kete.cadro.design.SideBySide
import digital.kete.cadro.design.Small
import digital.kete.cadro.design.Toggle
import digital.kete.cadro.design.TopLine
import digital.kete.cadro.design.Type
import digital.kete.cadro.design.Wave
import digital.kete.cadro.design.palette
import digital.kete.cadro.domain.Edit
import digital.kete.cadro.domain.Project
import digital.kete.cadro.domain.Shot
import digital.kete.cadro.domain.Sound
import digital.kete.cadro.domain.SoundRole
import digital.kete.cadro.domain.Timeline
import digital.kete.cadro.domain.apply
import digital.kete.cadro.domain.speechSpans
import digital.kete.cadro.domain.version
import digital.kete.cadro.media.Levels
import digital.kete.cadro.media.VoiceTrack
import digital.kete.cadro.media.rememberProjectPlayer
import digital.kete.cadro.ui.DarkScreen
import digital.kete.cadro.ui.LocalTools
import digital.kete.cadro.ui.Page
import digital.kete.cadro.ui.Playing
import digital.kete.cadro.ui.clock
import digital.kete.cadro.ui.edit
import digital.kete.cadro.ui.long
import digital.kete.cadro.ui.project
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

/** Speak while the video plays, listen, then keep. The previous voice stays until then. */
@Composable
fun Narrate(id: String, onBack: () -> Unit) {
    val tools = LocalTools.current
    val project = project(id).value ?: return
    val saved = project.sound(SoundRole.VOICE)
    var draft by rememberSaveable { mutableStateOf(saved?.let(Json::encodeToString)) }
    val sound = remember(draft) { draft?.let { Json.decodeFromString<Sound>(it) } }
    if (sound == null) DarkScreen { Speaking(project, { if (saved != null) draft = Json.encodeToString(saved) else onBack() }) { draft = Json.encodeToString(it) } }
    else Heard(project, sound, saved != null, onBack, { draft = Json.encodeToString(it) }, { draft = null }) { tools.edit(id, Edit.PutSound(sound)); onBack() }
}

private enum class Step { READY, STARTING, SPEAKING, PAUSED, READING }

@Composable
private fun Speaking(project: Project, onLeave: () -> Unit, onSpoken: (Sound) -> Unit) {
    val tools = LocalTools.current
    val context = LocalContext.current
    val player = rememberProjectPlayer(quiet = true)
    val timeline = remember(project) { Timeline.of(project.version().copy(sounds = emptyList()), withTexts = false) }
    var step by remember { mutableStateOf(Step.READY) }
    var problem by rememberSaveable { mutableStateOf<Int?>(null) }
    var track by remember { mutableStateOf<VoiceTrack?>(null) }
    var startedAt by remember { mutableStateOf(0L) }
    LaunchedEffect(timeline) { player.show(timeline, 0) }

    fun finish() {
        val recorded = track ?: return
        track = null
        step = Step.READING
        val until = player.positionMs
        player.pause()
        tools.scope.launch {
            val ok = recorded.stop()
            val levels = if (ok) Levels.of(recorded.file.path) else emptyList()
            if (levels.isEmpty() || until - startedAt < 300) { problem = R.string.narrate_failed; step = Step.READY; player.seek(0) }
            else onSpoken(Sound(role = SoundRole.VOICE, file = recorded.file.path, lengthMs = levels.size * Levels.STEP_MS, atMs = startedAt, speech = speechSpans(levels, Levels.STEP_MS)))
        }
    }
    val end by rememberUpdatedState(::finish)
    fun begin() { problem = null; step = Step.STARTING; player.seek(0); player.play() }
    // The voice starts exactly when the picture moves.
    LaunchedEffect(player.playing) {
        if (player.playing && step == Step.STARTING) try {
            track = VoiceTrack(context, tools.media.create("m4a")).also { it.start() }
            startedAt = player.positionMs
            step = Step.SPEAKING
        } catch (e: Exception) { Log.w("Cadro", "microphone refused", e); player.pause(); problem = R.string.narrate_failed; step = Step.READY }
    }
    // The picture hesitates: the voice waits with it, or they would drift apart.
    LaunchedEffect(player.playing) { if (step == Step.SPEAKING && !player.ended) track?.run { if (player.playing) resume() else pause() } }
    LaunchedEffect(player.ended) { if (player.ended) end() }
    LaunchedEffect(player.failed) { if (player.failed) { end(); problem = R.string.play_failed } }
    LifecycleStartEffect(Unit) { onStopOrDispose { end() } }
    val view = LocalView.current
    LaunchedEffect(step) { view.keepScreenOn = step != Step.READY }
    BackHandler { if (step == Step.SPEAKING || step == Step.PAUSED) finish() else onLeave() }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) begin() else problem = R.string.narrate_no_mic }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        Playing(player, timeline)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color(0xB8000000), .24f to Color(0x1A000000), .4f to Color(0x1A000000), .74f to Color(0xD9000000))))
        if (step == Step.READY || step == Step.READING) Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            IconAction(Icon.Close, stringResource(R.string.close), onLeave, Modifier.padding(4.dp))
            Spacer(Modifier.weight(1f))
            Column(Modifier.padding(horizontal = 20.dp)) {
                Text(stringResource(if (step == Step.READING) R.string.narrate_reading else R.string.narrate_title), style = Type.name)
                Text(problem?.let { stringResource(it) } ?: stringResource(R.string.narrate_text, long(timeline.lengthMs)), Modifier.padding(top = 6.dp), style = Type.info)
                Item(
                    stringResource(R.string.narrate_lower), Modifier.padding(top = 10.dp), detail = stringResource(R.string.narrate_lower_text),
                    trail = { Toggle(project.lowerUnderVoice, stringResource(R.string.narrate_lower), { tools.edit(project.id, Edit.LowerUnderVoice(it)) }) },
                )
            }
            val label = stringResource(R.string.narrate_start)
            Box(
                Modifier.align(Alignment.CenterHorizontally).padding(14.dp).size(80.dp).border(4.dp, Color.White, CircleShape).clip(CircleShape)
                    .clickable(step == Step.READY, role = Role.Button) { if (tools.canListen()) begin() else ask.launch(Manifest.permission.RECORD_AUDIO) }
                    .semantics { contentDescription = label }.padding(9.dp).clip(CircleShape).background(palette.red),
            )
        } else Running(timeline, player.positionMs, step == Step.PAUSED, {
            if (step == Step.PAUSED) { track?.resume(); player.play(); step = Step.SPEAKING } else if (step == Step.SPEAKING) { track?.pause(); player.pause(); step = Step.PAUSED }
        }, ::finish)
    }
}

@Composable
private fun Running(timeline: Timeline, at: Long, paused: Boolean, onPause: () -> Unit, onStop: () -> Unit) = Box(Modifier.fillMaxSize().border(8.dp, palette.red)) {
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        Progress(timeline.shots, at, Modifier.padding(26.dp, 14.dp, 26.dp, 14.dp))
        Text(
            stringResource(if (paused) R.string.narrate_paused else R.string.sound_your_voice),
            Modifier.align(Alignment.CenterHorizontally).clip(Small).background(palette.red).padding(14.dp, 7.dp), color = Color.White, style = Type.title,
        )
        Spacer(Modifier.weight(1f))
        val now = timeline.shotAt(at)
        val next = timeline.shots.getOrNull(timeline.shots.indexOf(now) + 1)
        Column(Modifier.padding(horizontal = 26.dp)) {
            Text(now?.section?.name.orEmpty(), style = Type.name)
            Text(next?.let { stringResource(R.string.narrate_next, it.section.name) } ?: stringResource(R.string.narrate_last), Modifier.padding(top = 6.dp), style = Type.info)
            Figure(stringResource(R.string.time_of, clock(at), clock(timeline.lengthMs)), Modifier.padding(top = 10.dp))
        }
        Foot(Modifier.padding(horizontal = 4.dp), line = false) {
            SideBySide({ Action(stringResource(if (paused) R.string.narrate_resume else R.string.pause), onPause, it, icon = if (paused) Icon.Play else Icon.Pause, fill = palette.soft) }) {
                Action(stringResource(R.string.film_stop), onStop, it, Look.PRIMARY)
            }
        }
    }
}

@Composable
private fun Progress(shots: List<Shot>, at: Long, modifier: Modifier) = Row(modifier.fillMaxWidth(), Arrangement.spacedBy(3.dp)) {
    shots.forEach { shot ->
        Box(Modifier.weight(shot.lengthMs.toFloat().coerceAtLeast(1f)).height(4.dp).clip(CircleShape).background(Color(0x66FFFFFF))) {
            Box(Modifier.fillMaxWidth(((at - shot.atMs) / shot.lengthMs.toFloat()).coerceIn(0f, 1f)).height(4.dp).background(Color.White))
        }
    }
}

@Composable
private fun Heard(project: Project, sound: Sound, kept: Boolean, onBack: () -> Unit, onChange: (Sound) -> Unit, onRedo: () -> Unit, onKeep: () -> Unit) {
    val tools = LocalTools.current
    val player = rememberProjectPlayer()
    val timeline = remember(project, sound) { Timeline.of(project.version().apply(Edit.PutSound(sound))) }
    LaunchedEffect(timeline) { player.show(timeline) }
    val levels = levels(sound.file)
    Page {
        TopLine(stringResource(R.string.sound_your_voice), onBack, stringResource(R.string.back)) {
            if (kept) IconAction(Icon.Trash, stringResource(R.string.narrate_delete), { tools.edit(project.id, Edit.RemoveSound(SoundRole.VOICE)); onBack() })
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 16.dp)) {
            Box(Modifier.align(Alignment.CenterHorizontally).size(191.dp, 340.dp).background(Color(0xFF111111)), Alignment.Center) {
                Playing(player, timeline, inPage = true)
                IconAction(if (player.playing) Icon.Pause else Icon.Play, stringResource(if (player.playing) R.string.pause else R.string.sound_listen), { if (player.playing) player.pause() else player.play() }, dark = true)
            }
            if (player.failed) Quiet(stringResource(R.string.play_failed), Modifier.padding(top = 10.dp))
            Box(Modifier.padding(top = 16.dp).fillMaxWidth().height(64.dp).clip(Medium).background(palette.soft)) { Wave(levels, bars = 80) }
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), Arrangement.SpaceBetween) { Figure(clock(player.positionMs)); Figure(clock(timeline.lengthMs)) }
            Volume(sound.volume, sound.id) { onChange(sound.copy(volume = it)) }
            Item(stringResource(R.string.narrate_lower), detail = stringResource(R.string.narrate_lower_text), trail = { Toggle(project.lowerUnderVoice, stringResource(R.string.narrate_lower), { tools.edit(project.id, Edit.LowerUnderVoice(it)) }) })
        }
        Foot { SideBySide({ Action(stringResource(R.string.narrate_redo), onRedo, it, icon = Icon.Undo) }) { Action(stringResource(R.string.keep), onKeep, it, Look.PRIMARY) } }
    }
}
