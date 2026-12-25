package digital.kete.cadro.features.media

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import digital.kete.cadro.R
import digital.kete.cadro.design.Action
import digital.kete.cadro.design.Foot
import digital.kete.cadro.design.Glyph
import digital.kete.cadro.design.Heading
import digital.kete.cadro.design.Icon
import digital.kete.cadro.design.IconAction
import digital.kete.cadro.design.Look
import digital.kete.cadro.design.Medium
import digital.kete.cadro.design.Picture
import digital.kete.cadro.design.Quiet
import digital.kete.cadro.design.SideBySide
import digital.kete.cadro.design.TopLine
import digital.kete.cadro.design.Type
import digital.kete.cadro.design.framed
import digital.kete.cadro.design.palette
import digital.kete.cadro.design.thumbOf
import digital.kete.cadro.domain.Edit
import digital.kete.cadro.domain.Section
import digital.kete.cadro.domain.Take
import digital.kete.cadro.domain.TakeKind
import digital.kete.cadro.media.LoopingVideo
import digital.kete.cadro.ui.LocalTools
import digital.kete.cadro.ui.Page
import digital.kete.cadro.ui.edit
import digital.kete.cadro.ui.project
import java.io.File

/** Where the takes of a section can lead. */
interface TakesPaths {
    fun back()
    fun compare(take: String)
    fun adjust()
    fun retake()
}

/** Every take of a section. Touching one shows it; only the button puts it in the video. */
@Composable
fun Takes(id: String, sectionId: String, paths: TakesPaths) {
    val tools = LocalTools.current
    val project = project(id).value ?: return
    val section = project.section(sectionId)
    val kept = section?.take
    if (section == null || kept == null) return LaunchedEffect(Unit) { paths.back() }
    var looked by rememberSaveable { mutableStateOf<String?>(null) }
    val take = section.takes.firstOrNull { it.id == looked } ?: kept
    val inVideo = take.id == kept.id
    val several = section.takes.size > 1
    Page {
        TopLine(section.name, paths::back, stringResource(R.string.back)) {
            IconAction(Icon.Trash, stringResource(R.string.take_delete), { looked = null; tools.edit(id, Edit.RemoveTake(sectionId, take.id)) }, enabled = several)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 16.dp)) {
            key(take.id) {
                Preview(project, section.copy(takeId = take.id), take, 380, Modifier.align(Alignment.CenterHorizontally)) { height ->
                    Picture(still(take), Modifier.framed(project.format, height.dp).clip(Medium), large = true)
                }
            }
            Quiet(stringResource(if (inVideo) R.string.takes_in_video else R.string.takes_aside), Modifier.align(Alignment.CenterHorizontally).padding(vertical = 10.dp).semantics { liveRegion = LiveRegionMode.Polite })
            TakeRow(section, take.id) { looked = it }
        }
        Foot {
            SideBySide({
                if (several) Action(stringResource(R.string.compare), { paths.compare(take.id) }, it, icon = Icon.Copy)
                else Action(stringResource(R.string.film_retake), paths::retake, it, icon = Icon.Undo)
            }) {
                if (inVideo) Action(stringResource(R.string.section_adjust), paths::adjust, it, Look.PRIMARY, Icon.Cut)
                else Action(stringResource(R.string.takes_choose), { tools.edit(id, Edit.ChooseTake(sectionId, take.id)) }, it, Look.PRIMARY)
            }
        }
    }
}

/** Two takes playing at the same time: the one of the video, and another. */
@Composable
fun Compare(id: String, sectionId: String, first: String, onBack: () -> Unit) {
    val tools = LocalTools.current
    val project = project(id).value ?: return
    val section = project.section(sectionId) ?: return LaunchedEffect(Unit) { onBack() }
    val kept = section.take
    if (kept == null || section.takes.size < 2) return LaunchedEffect(Unit) { onBack() }
    var looked by rememberSaveable { mutableStateOf(first) }
    // The two stay in place when the choice changes.
    var pair by rememberSaveable { mutableStateOf<List<String>>(emptyList()) }
    var again by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(looked, section.takes.size) {
        val now = section.takes.map { it.id }
        val other = looked.takeIf { it in now && it != kept.id } ?: now.last { it != kept.id }
        if (pair.size != 2 || other !in pair || pair.any { it !in now }) pair = listOf(other, kept.id)
    }
    Page {
        TopLine(stringResource(R.string.compare), onBack, stringResource(R.string.back))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 16.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                pair.mapNotNull { one -> section.takes.firstOrNull { it.id == one } }.forEach { take ->
                    val inVideo = take.id == kept.id
                    Column(Modifier.weight(1f), Arrangement.spacedBy(6.dp)) {
                        Box(Modifier.fillMaxWidth().aspectRatio(project.format.width / project.format.height.toFloat()).clip(Medium).background(palette.soft)) {
                            Picture(still(take), Modifier.fillMaxSize())
                            if (take.kind != TakeKind.PICTURE) key(take.id, again) { LoopingVideo(Uri.fromFile(File(take.shownFile)), Modifier.fillMaxSize(), fromMs = take.startMs, lengthMs = take.keptMs) }
                        }
                        Text(stringResource(R.string.take_n, section.takes.indexOf(take) + 1), style = Type.strong)
                        Quiet(stringResource(if (inVideo) R.string.compare_in_video else R.string.compare_aside))
                        Action(stringResource(if (inVideo) R.string.compare_leave else R.string.compare_choose), { if (inVideo) onBack() else tools.edit(id, Edit.ChooseTake(sectionId, take.id)) }, Modifier.fillMaxWidth(), if (inVideo) Look.SMALL else Look.PRIMARY)
                    }
                }
            }
            if (section.takes.size > 2) { Heading(stringResource(R.string.compare_with)); TakeRow(section, pair.firstOrNull { it != kept.id }) { looked = it } }
        }
        Foot { Action(stringResource(R.string.compare_replay), { again++ }, Modifier.fillMaxWidth(), icon = Icon.Play) }
    }
}

@Composable
internal fun TakeRow(section: Section, shown: String?, onPick: (String) -> Unit) = Row(Modifier.horizontalScroll(rememberScrollState()).selectableGroup(), Arrangement.spacedBy(10.dp)) {
    section.takes.forEachIndexed { i, take ->
        val on = take.id == shown
        Column(Modifier.clip(Medium).selectable(on, role = Role.RadioButton) { onPick(take.id) }.padding(4.dp), Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally) {
            Box(Modifier.size(72.dp, 104.dp).clip(Medium).then(if (on) Modifier.border(2.5.dp, palette.accent, Medium) else Modifier).padding(if (on) 5.dp else 0.dp)) {
                Picture(still(take), Modifier.fillMaxSize().clip(Medium))
                if (take.id == section.take?.id) Box(Modifier.align(Alignment.BottomEnd).padding(4.dp).clip(Medium).background(palette.accent).padding(4.dp)) { Glyph(Icon.Check, 15.dp, palette.onAccent) }
            }
            Text(stringResource(R.string.take_n, i + 1), style = Type.tiny, textAlign = TextAlign.Center)
        }
    }
}

private fun still(take: Take) = if (take.kind == TakeKind.PICTURE) File(take.file) else thumbOf(take.shownFile)
