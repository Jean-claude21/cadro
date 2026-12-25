package digital.kete.cadro.features.video

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import digital.kete.cadro.R
import digital.kete.cadro.design.Action
import digital.kete.cadro.design.Choice
import digital.kete.cadro.design.Field
import digital.kete.cadro.design.Icon
import digital.kete.cadro.design.IconAction
import digital.kete.cadro.design.Item
import digital.kete.cadro.design.Look
import digital.kete.cadro.design.Quiet
import digital.kete.cadro.design.Sheet
import digital.kete.cadro.design.SideBySide
import digital.kete.cadro.design.Toggle
import digital.kete.cadro.design.Type
import digital.kete.cadro.domain.Edit
import digital.kete.cadro.domain.MAX_SECTION_MS
import digital.kete.cadro.domain.Part
import digital.kete.cadro.domain.Project
import digital.kete.cadro.domain.SECOND
import digital.kete.cadro.domain.Section
import digital.kete.cadro.domain.TakeKind
import digital.kete.cadro.domain.sayingMs
import digital.kete.cadro.ui.LocalTools
import digital.kete.cadro.ui.TimeStepper
import digital.kete.cadro.ui.edit
import digital.kete.cadro.ui.kind
import digital.kete.cadro.ui.locale
import digital.kete.cadro.ui.number
import digital.kete.cadro.ui.short

/** Everything about one section. Each change is kept at once. */
@Composable
internal fun SectionSheet(project: Project, section: Section, paths: VideoPaths, onClose: () -> Unit, onDelete: () -> Unit) = Sheet(onClose) {
    val tools = LocalTools.current
    val change = { edit: Edit -> tools.edit(project.id, edit) }
    val at = project.sections.indexOf(section)
    val take = section.take
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.section_n, at + 1), Modifier.weight(1f).semantics { heading() }, style = Type.title)
        IconAction(Icon.Copy, stringResource(R.string.duplicate), { change(Edit.DuplicateSection(section.id)); onClose() })
        IconAction(Icon.Trash, stringResource(R.string.delete), onDelete)
    }
    Field(section.name, { change(Edit.NameSection(section.id, it)) }, stringResource(R.string.section_name), maxLength = 60)
    Item(stringResource(R.string.section_time), detail = kind(section), trail = { TimeStepper(project.id, section) })
    Field(section.tip, { change(Edit.SetTip(section.id, it)) }, stringResource(R.string.section_tip), hint = stringResource(R.string.section_tip_hint))
    Field(section.script, { change(Edit.SetScript(section.id, it)) }, stringResource(R.string.section_script), Modifier.padding(top = 14.dp), stringResource(R.string.section_script_hint), maxLength = 600)
    val saying = sayingMs(section.script)
    if (saying > 0 && take == null) {
        val whole = ((saying + SECOND - 1) / SECOND * SECOND).coerceAtMost(MAX_SECTION_MS)
        if (saying > section.plannedMs) Item(stringResource(R.string.script_long, number(whole, locale())), bold = false, icon = Icon.Alert, trail = { Action(stringResource(R.string.script_fit, short(whole)), { change(Edit.SetLength(section.id, whole)) }, look = Look.SMALL) })
        else Quiet(stringResource(R.string.script_time, number(whole, locale())), Modifier.padding(top = 6.dp))
    }
    Field(section.text, { change(Edit.SetText(section.id, it)) }, stringResource(R.string.section_text), Modifier.padding(top = 14.dp), stringResource(R.string.section_text_hint))
    Text(stringResource(R.string.section_part), Modifier.padding(top = 16.dp, bottom = 6.dp), style = Type.label)
    Choice(listOf(Part.START to stringResource(R.string.part_start), Part.CORE to stringResource(R.string.part_middle), Part.END to stringResource(R.string.part_end)), section.part, { change(Edit.SetPart(section.id, it)) })
    if (section.part != Part.CORE) Quiet(stringResource(R.string.part_text), Modifier.padding(top = 6.dp))
    Field(section.place, { change(Edit.SetPlace(section.id, it)) }, stringResource(R.string.section_set), Modifier.padding(top = 14.dp), stringResource(R.string.section_set_hint), maxLength = 40)
    Item(stringResource(R.string.section_place), detail = stringResource(R.string.section_place_n, at + 1, project.sections.size), modifier = Modifier.padding(top = 6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Action(stringResource(R.string.section_earlier), { change(Edit.MoveSection(section.id, at - 1)) }, look = Look.SMALL, enabled = at > 0)
            Action(stringResource(R.string.section_later), { change(Edit.MoveSection(section.id, at + 1)) }, look = Look.SMALL, enabled = at < project.sections.lastIndex)
        }
    }
    if (take == null) stringResource(R.string.section_film_last).let { label ->
        Item(label, detail = stringResource(R.string.section_film_last_text), trail = { Toggle(section.filmLast, label, { change(Edit.SetFilmLast(section.id, it)) }) })
    } else if (take.hasSound) stringResource(R.string.section_keep_sound).let { label ->
        Item(label, trail = { Toggle(!section.muted, label, { change(Edit.Mute(section.id, !it)) }) })
    }
    if (take == null) Item(stringResource(R.string.library), detail = stringResource(R.string.library_use_text), icon = Icon.Film, onClick = { onClose(); paths.library(section.id) })
    Spacer(Modifier.height(8.dp))
    if (take == null) SideBySide({ Action(stringResource(R.string.section_use_picture), { onClose(); paths.fill(section.id) }, it, icon = Icon.Photo) }) {
        Action(stringResource(R.string.video_film), { onClose(); paths.film(section.id) }, it, Look.PRIMARY, Icon.Camera)
    } else SideBySide({
        val picture = take.kind == TakeKind.PICTURE
        Action(stringResource(if (picture) R.string.section_crop else R.string.section_adjust), { onClose(); paths.adjust(section) }, it, icon = if (picture) Icon.Photo else Icon.Cut)
    }) { Action(stringResource(R.string.done), onClose, it, Look.PRIMARY) }
}
