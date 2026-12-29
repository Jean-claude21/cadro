package digital.kete.cadro.features.media

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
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
import digital.kete.cadro.design.Crop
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
import digital.kete.cadro.design.framed
import digital.kete.cadro.design.thumbOf
import digital.kete.cadro.domain.Edit
import digital.kete.cadro.domain.Project
import digital.kete.cadro.domain.SECOND
import digital.kete.cadro.domain.Section
import digital.kete.cadro.domain.Span
import digital.kete.cadro.domain.Take
import digital.kete.cadro.domain.TakeKind
import digital.kete.cadro.domain.Timeline
import digital.kete.cadro.domain.sourceMs
import digital.kete.cadro.domain.silentParts
import digital.kete.cadro.media.Filmstrip
import digital.kete.cadro.media.Levels
import digital.kete.cadro.media.rememberProjectPlayer
import digital.kete.cadro.ui.LocalTools
import digital.kete.cadro.ui.Page
import digital.kete.cadro.ui.Playing
import digital.kete.cadro.ui.TimeStepper
import digital.kete.cadro.ui.edit
import digital.kete.cadro.ui.locale
import digital.kete.cadro.ui.long
import digital.kete.cadro.ui.number
import digital.kete.cadro.ui.project
import digital.kete.cadro.ui.short
import java.io.File

/** Where adjusting can lead. */
interface AdjustPaths {
    fun back()
    fun replace(section: String)
    fun retake(section: String)
    fun takes(section: String)
    fun behind(section: String)
    fun rework(section: String)
}

/** What fills a section: its framing, its part, its length. Every change is kept at once and can be undone by another. */
@Composable
fun Adjust(id: String, sectionId: String, paths: AdjustPaths) {
    val tools = LocalTools.current
    val project = project(id).value ?: return
    val section = project.section(sectionId)
    val take = section?.take
    if (section == null || take == null) return LaunchedEffect(Unit) { paths.back() }
    val picture = take.kind == TakeKind.PICTURE
    var framing by remember(take.id) { mutableStateOf(take.framing) }
    fun frame() { if (framing != take.framing) tools.edit(id, Edit.Frame(sectionId, framing)) }
    Page {
        TopLine(section.name, paths::back, stringResource(R.string.back)) {
            IconAction(Icon.Trash, stringResource(R.string.take_delete), { tools.edit(id, Edit.RemoveTake(sectionId)); paths.back() })
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 16.dp)) {
            Preview(project, section, take, if (picture || take.kind == TakeKind.IMPORTED) 320 else 280, Modifier.align(Alignment.CenterHorizontally)) {
                Crop(if (picture) File(take.file) else thumbOf(take.shownFile), framing, { framing = it }, ::frame, stringResource(R.string.crop_hint), it.dp, format = project.format)
            }
            Quiet(stringResource(R.string.crop_hint), Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp))
            if (take.kind != TakeKind.FILMED) {
                Text(stringResource(R.string.crop_size), Modifier.padding(top = 8.dp), style = Type.label)
                Range(framing.zoom, { framing = framing.copy(zoom = it).safe() }, stringResource(R.string.crop_size), range = 1f..3f, onDone = ::frame)
            }
            if (picture) {
                Item(stringResource(R.string.section_time), trail = { TimeStepper(id, section) })
                Line()
                Item(stringResource(R.string.crop_drift), detail = stringResource(R.string.crop_drift_text), trail = { Toggle(take.drift, stringResource(R.string.crop_drift), { tools.edit(id, Edit.SetDrift(sectionId, it)) }) })
            } else Trimming(id, section, take, { paths.takes(sectionId) }, { paths.rework(sectionId) }) { paths.behind(sectionId) }
        }
        Foot {
            SideBySide({
                if (take.kind == TakeKind.FILMED) Action(stringResource(R.string.film_retake), { paths.retake(sectionId) }, it, icon = Icon.Undo)
                else Action(stringResource(R.string.replace), { paths.replace(sectionId) }, it, icon = Icon.Photo)
            }) { Action(stringResource(R.string.done), paths::back, it, Look.PRIMARY) }
        }
    }
}

/** The framing by default, and the real result while it plays. */
@Composable
internal fun Preview(project: Project, section: Section, take: Take, height: Int, modifier: Modifier, still: @Composable (Int) -> Unit) = Box(modifier, Alignment.Center) {
    val player = rememberProjectPlayer()
    var watching by rememberSaveable { mutableStateOf(false) }
    val alone = remember(section, project.textStyle, project.showTexts) { Timeline.of(project.copy(sections = listOf(section), sounds = emptyList())) }
    LaunchedEffect(alone) { player.show(alone, 0) }
    LaunchedEffect(player.ended) { if (player.ended) watching = false }
    if (watching) Box(Modifier.framed(project.format, height.dp)) { Playing(player, alone, inPage = true) } else still(height)
    if (take.kind != TakeKind.PICTURE || take.drift) IconAction(
        if (watching) Icon.Pause else Icon.Play, stringResource(if (watching) R.string.pause else R.string.video_play),
        { if (watching) { player.pause(); watching = false } else { watching = true; player.seek(0); player.play() } },
        Modifier.align(Alignment.BottomEnd).padding(8.dp), dark = true,
    )
}

@Composable
private fun Trimming(id: String, section: Section, take: Take, onTakes: () -> Unit, onRework: () -> Unit, onBehind: () -> Unit) {
    val tools = LocalTools.current
    var from by remember(take.id, take.startMs) { mutableLongStateOf(take.startMs) }
    // What was kept when the page opened, so that a cut can be taken back.
    val whole = rememberSaveable(take.id) { take.keptMs }
    val filmed = section.takes.filter { it.kind == TakeKind.FILMED }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 14.dp)) {
        if (section.takes.size > 1) Item(stringResource(R.string.take_of, section.takes.indexOf(take) + 1, section.takes.size), detail = stringResource(R.string.takes_see), onClick = onTakes)
        if (filmed.any { it.id == take.id } && maxOf(whole, take.keptMs) - section.plannedMs >= SECOND / 2) Item(
            stringResource(R.string.film_planned_filmed, number(section.plannedMs, locale()), number(maxOf(whole, take.keptMs), locale())), bold = false,
            trail = {
                val cut = take.keptMs > section.plannedMs
                Action(stringResource(if (cut) R.string.take_cut else R.string.take_keep_all, short(if (cut) section.plannedMs else whole)), { tools.edit(id, Edit.Trim(section.id, take.startMs, if (cut) section.plannedMs else whole)) }, look = Look.SMALL)
            },
        )
        if (take.hasSound && !section.muted) {
            val found by produceState<List<Span>?>(null, take.file, take.startMs, take.keptMs) { value = silentParts(Levels.of(take.file), Levels.STEP_MS, take.startMs, take.startMs + take.keptMs) }
            val gain = found.orEmpty().sumOf { it.toMs - it.fromMs }
            stringResource(R.string.silence).let { label ->
                if (take.cut || gain > 0) Item(
                    label, detail = if (take.cut) stringResource(R.string.silence_done, long(take.keptMs - take.sourceMs)) else pluralStringResource(R.plurals.silence_found, found!!.size, found!!.size, long(gain)),
                    trail = { Toggle(take.cut, label, { on -> tools.edit(id, Edit.CutSilences(section.id, if (on) found.orEmpty() else emptyList())) }) },
                )
            }
        }
        Item(stringResource(R.string.section_time), trail = { TimeStepper(id, section) })
        Text(stringResource(R.string.take_slide), style = Type.strong)
        PartPicker(take.lengthMs, from, take.keptMs, { from = it }, { tools.edit(id, Edit.Trim(section.id, from, take.keptMs)) }, stringResource(R.string.take_start), long(from)) { Filmstrip(take.file, take.lengthMs) }
        val done = listOfNotNull(
            speedName(take.speed).takeIf { take.speed != 100 }, stringResource(R.string.rework_held).takeIf { take.hold != null },
            stringResource(R.string.rework_spilled).takeIf { section.soundBeforeMs + section.soundAfterMs > 0 },
        )
        Item(stringResource(R.string.rework), detail = done.joinToString(", ").ifEmpty { stringResource(R.string.rework_text) }, icon = Icon.Cut, onClick = onRework)
        Item(stringResource(R.string.behind), detail = behindName(take.scene?.backdrop), icon = Icon.Person, onClick = onBehind)
        // The end signal is short; the spoken words last longer than a second.
        if (take.silences.any { it.toMs - it.fromMs >= SECOND }) Item(
            stringResource(R.string.take_word), detail = stringResource(R.string.take_word_text),
            trail = { Toggle(take.silenced, stringResource(R.string.take_word), { tools.edit(id, Edit.SetSilenced(section.id, it)) }) },
        )
    }
}
