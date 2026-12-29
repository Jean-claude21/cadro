package digital.kete.cadro.features.media

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import digital.kete.cadro.R
import digital.kete.cadro.design.Action
import digital.kete.cadro.design.Heading
import digital.kete.cadro.design.Icon
import digital.kete.cadro.design.Item
import digital.kete.cadro.design.Line
import digital.kete.cadro.design.Medium
import digital.kete.cadro.design.PartPicker
import digital.kete.cadro.design.Quiet
import digital.kete.cadro.design.SideBySide
import digital.kete.cadro.design.Slides
import digital.kete.cadro.design.Stepper
import digital.kete.cadro.design.TopLine
import digital.kete.cadro.design.framed
import digital.kete.cadro.design.palette
import digital.kete.cadro.domain.Edit
import digital.kete.cadro.domain.Hold
import digital.kete.cadro.domain.LONGEST_HOLD
import digital.kete.cadro.domain.SECOND
import digital.kete.cadro.domain.SHORTEST_HOLD
import digital.kete.cadro.domain.Section
import digital.kete.cadro.domain.Take
import digital.kete.cadro.domain.TakeKind
import digital.kete.cadro.domain.soundRoom
import digital.kete.cadro.domain.splits
import digital.kete.cadro.media.Filmstrip
import digital.kete.cadro.media.Thumbs
import digital.kete.cadro.ui.LocalTools
import digital.kete.cadro.ui.Page
import digital.kete.cadro.ui.edit
import digital.kete.cadro.ui.locale
import digital.kete.cadro.ui.long
import digital.kete.cadro.ui.project
import digital.kete.cadro.ui.short
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val SPEEDS = listOf(25, 50, 75, 100, 150, 200, 400)

/** "0.5×", with the separator of the language. */
@Composable
internal fun speedName(percent: Int): String = stringResource(R.string.rework_times, String.format(locale(), "%.2f", percent / 100.0).trimEnd('0').trimEnd('.', ','))

/** Speed, cut, still picture and sound around: everything that changes when things happen, on one page. */
@Composable
fun Rework(id: String, sectionId: String, onBack: () -> Unit, onSplit: () -> Unit) {
    val tools = LocalTools.current
    val project = project(id).value ?: return
    val section = project.section(sectionId)
    val take = section?.take?.takeIf { it.kind != TakeKind.PICTURE }
    if (section == null || take == null) return LaunchedEffect(Unit) { onBack() }
    var chosen by rememberSaveable(take.id) { mutableLongStateOf(take.startMs + take.keptMs / 2) }
    val at = chosen.coerceIn(take.startMs, take.startMs + take.keptMs)
    var busy by remember { mutableStateOf(false) }
    var failed by rememberSaveable { mutableStateOf(false) }
    val second = stringResource(R.string.rework_second, section.name)
    Page {
        TopLine(stringResource(R.string.rework), onBack, stringResource(R.string.back))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 20.dp)) {
            Preview(project, section, take, 260, Modifier.align(Alignment.CenterHorizontally)) { height -> Moment(take, at, Modifier.framed(project.format, height.dp).clip(Medium)) }
            Heading(stringResource(R.string.rework_moment))
            PartPicker(take.keptMs, at - take.startMs, 0, { chosen = take.startMs + it }, {}, stringResource(R.string.rework_moment), long(at - take.startMs)) { Filmstrip(take.shownFile, take.keptMs, fromMs = take.startMs) }
            Box(Modifier.padding(top = 10.dp)) {
                SideBySide({ Action(stringResource(R.string.rework_split), { tools.edit(id, Edit.Split(sectionId, at, second)); onSplit() }, it, icon = Icon.Cut, enabled = at in take.splits) }) {
                    Action(stringResource(R.string.rework_hold), {
                        busy = true
                        tools.scope.launch {
                            val file = tools.media.create("jpg")
                            failed = !Thumbs.still(take, at, file)
                            if (failed) file.delete() else tools.store.edit(id, Edit.SetHold(sectionId, Hold(file.path, at, 2 * SECOND)))
                            busy = false
                        }
                    }, it, icon = Icon.Photo, enabled = !busy)
                }
            }
            if (failed) Quiet(stringResource(R.string.rework_hold_failed), Modifier.padding(top = 8.dp))
            take.hold?.let { held ->
                fun last(ms: Long) = tools.edit(id, Edit.SetHold(sectionId, held.copy(ms = ms)))
                Item(stringResource(R.string.rework_held), Modifier.padding(top = 8.dp), detail = stringResource(R.string.rework_held_at, long((held.atMs - take.startMs).coerceAtLeast(0))), trail = {
                    Stepper(
                        short(held.ms), stringResource(R.string.rework_held_less), stringResource(R.string.rework_held_more),
                        if (held.ms > SHORTEST_HOLD) ({ last(held.ms - SECOND / 2) }) else null, if (held.ms < LONGEST_HOLD) ({ last(held.ms + SECOND / 2) }) else null,
                    )
                })
                Action(stringResource(R.string.rework_unhold), { tools.edit(id, Edit.SetHold(sectionId, null)) }, icon = Icon.Trash)
            }
            Heading(stringResource(R.string.rework_speed))
            Slides(SPEEDS.map { it to speedName(it) }, take.speed, { tools.edit(id, Edit.SetSpeed(sectionId, it)) })
            Quiet(stringResource(R.string.rework_lasts, long(section.lengthMs)), Modifier.padding(top = 8.dp))
            if (take.speed < 50) Quiet(stringResource(R.string.rework_slow), Modifier.padding(top = 4.dp))
            if (take.hasSound && !section.muted) Sounds(id, section, take, project.sections.firstOrNull()?.id != sectionId, project.sections.lastOrNull()?.id != sectionId)
        }
    }
}

/** What is on screen at this moment. The picture before stays until the next one is read. */
@Composable
private fun Moment(take: Take, atMs: Long, modifier: Modifier) {
    val seen by produceState<Bitmap?>(null, take.shownFile, atMs) { withContext(Dispatchers.IO) { runCatching { Thumbs.frame(take.shownFile, atMs, 480) }.getOrNull() }?.let { value = it } }
    Box(modifier.background(palette.soft)) { seen?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) } }
}

/** The sound can come before its picture or stay after it, as far as the file goes. */
@Composable
private fun Sounds(id: String, section: Section, take: Take, before: Boolean, after: Boolean) {
    if (!before && !after) return
    val tools = LocalTools.current
    val (early, late) = take.soundRoom
    @Composable
    fun Side(name: Int, less: Int, more: Int, now: Long, room: Long, change: (Long) -> Unit) {
        val shown = minOf(now, room)
        Item(stringResource(name), detail = stringResource(R.string.rework_no_room).takeIf { room < ROOM }, trail = if (room < ROOM) null else ({
            Stepper(short(shown), stringResource(less), stringResource(more), if (shown > 0) ({ change((shown - STEP).coerceAtLeast(0)) }) else null, if (shown < room) ({ change(minOf(room, shown + STEP)) }) else null)
        }))
    }
    Heading(stringResource(R.string.rework_sound))
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (before) Side(R.string.rework_before, R.string.rework_before_less, R.string.rework_before_more, section.soundBeforeMs, early) { tools.edit(id, Edit.Spill(section.id, it, section.soundAfterMs)) }
        if (before && after) Line()
        if (after) Side(R.string.rework_after, R.string.rework_after_less, R.string.rework_after_more, section.soundAfterMs, late) { tools.edit(id, Edit.Spill(section.id, section.soundBeforeMs, it)) }
    }
}

private const val STEP = 500L
private const val ROOM = 200L
