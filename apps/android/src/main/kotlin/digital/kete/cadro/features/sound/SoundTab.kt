package digital.kete.cadro.features.sound

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import digital.kete.cadro.R
import digital.kete.cadro.design.Action
import digital.kete.cadro.design.Band
import digital.kete.cadro.design.Foot
import digital.kete.cadro.design.Glyph
import digital.kete.cadro.design.Heading
import digital.kete.cadro.design.Icon
import digital.kete.cadro.design.IconAction
import digital.kete.cadro.design.Item
import digital.kete.cadro.design.Line
import digital.kete.cadro.design.Look
import digital.kete.cadro.design.Quiet
import digital.kete.cadro.design.Small
import digital.kete.cadro.design.Thumb
import digital.kete.cadro.design.Type
import digital.kete.cadro.design.Wave
import digital.kete.cadro.design.dashed
import digital.kete.cadro.design.palette
import digital.kete.cadro.domain.Edit
import digital.kete.cadro.domain.Project
import digital.kete.cadro.domain.Section
import digital.kete.cadro.domain.Sound
import digital.kete.cadro.domain.SoundRole
import digital.kete.cadro.domain.TakeKind
import digital.kete.cadro.media.Levels
import digital.kete.cadro.ui.LocalTools
import digital.kete.cadro.ui.edit
import digital.kete.cadro.ui.long

/** Everything that is heard, on one page: three tracks under the same pictures. */
@Composable
fun SoundTab(project: Project, onPlay: () -> Unit, onVoice: () -> Unit, onMusic: () -> Unit) = Column {
    val voice = project.sound(SoundRole.VOICE)
    val music = project.sound(SoundRole.MUSIC)
    val some = project.filled.isNotEmpty()
    LazyColumn(Modifier.weight(1f).padding(horizontal = 20.dp)) {
        item("tracks") {
            Column(Modifier.padding(top = 14.dp), Arrangement.spacedBy(6.dp)) {
                Band(project, height = 44.dp)
                Track(Icon.Mic, stringResource(R.string.sound_voice), voice)
                Track(Icon.Note, stringResource(R.string.sound_music), music)
            }
            Heading(stringResource(R.string.sound_added))
            if (some) {
                Item(
                    stringResource(if (voice != null) R.string.sound_your_voice else R.string.sound_narrate), icon = Icon.Mic, onClick = onVoice,
                    detail = if (voice != null) long(voice.lengthMs) else stringResource(R.string.sound_narrate_text),
                )
                Line()
                Item(
                    stringResource(if (music != null) R.string.sound_your_music else R.string.sound_add_music), icon = Icon.Note, onClick = onMusic,
                    detail = if (music != null) stringResource(if (music.lowerUnderVoice) R.string.sound_volume_low else R.string.sound_volume, music.volume) else stringResource(R.string.sound_add_music_text),
                )
            } else Quiet(stringResource(R.string.sound_first), Modifier.padding(vertical = 10.dp))
            if (project.sections.isNotEmpty()) Heading(stringResource(R.string.sound_sections))
        }
        itemsIndexed(project.sections, { _, s -> s.id }) { i, section -> SectionSound(project, section, i) }
    }
    if (some) Foot { Action(stringResource(R.string.sound_listen), onPlay, Modifier.fillMaxWidth(), Look.PRIMARY, Icon.Play) }
}

@Composable
private fun SectionSound(project: Project, section: Section, index: Int) {
    val tools = LocalTools.current
    val take = section.take
    val sounds = take?.hasSound == true
    Item(
        section.name, lead = { Thumb(section, index + 1, Modifier.size(36.dp, 46.dp), badge = false) },
        detail = stringResource(when { take == null -> R.string.section_to_fill; take.kind == TakeKind.PICTURE -> R.string.sound_no; !sounds -> R.string.sound_none; section.muted -> R.string.sound_off; else -> R.string.sound_on }),
        trail = if (!sounds) null else ({
            IconAction(if (section.muted) Icon.Mute else Icon.Loud, stringResource(if (section.muted) R.string.sound_unmute else R.string.sound_mute, section.name), { tools.edit(project.id, Edit.Mute(section.id, !section.muted)) })
        }),
    )
}

@Composable
private fun Track(icon: Icon, name: String, sound: Sound?) = Row(
    Modifier.fillMaxWidth().height(34.dp).clip(Small).then(if (sound == null) Modifier.dashed(palette.dash, 6.dp) else Modifier.background(palette.soft)).padding(horizontal = 10.dp),
    Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
) {
    Glyph(icon, 15.dp, palette.text2)
    Text(name, Modifier.widthIn(min = 56.dp), color = palette.text2, style = Type.tiny)
    if (sound != null) Box(Modifier.weight(1f)) { Wave(levels(sound.file)) }
}

/** The loudness of a file, empty while it is read. */
@Composable
internal fun levels(file: String): List<Float> {
    val levels by produceState(emptyList<Float>(), file) { value = Levels.of(file) }
    return levels
}
