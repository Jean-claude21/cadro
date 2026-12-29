package digital.kete.cadro.features.texts

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import digital.kete.cadro.R
import digital.kete.cadro.design.Action
import digital.kete.cadro.design.Choice
import digital.kete.cadro.design.Field
import digital.kete.cadro.design.Figure
import digital.kete.cadro.design.Foot
import digital.kete.cadro.design.Frame
import digital.kete.cadro.design.Icon
import digital.kete.cadro.design.IconAction
import digital.kete.cadro.design.Item
import digital.kete.cadro.design.Line
import digital.kete.cadro.design.Look
import digital.kete.cadro.design.Medium
import digital.kete.cadro.design.Picture
import digital.kete.cadro.design.Quiet
import digital.kete.cadro.design.SideBySide
import digital.kete.cadro.design.Tag
import digital.kete.cadro.design.Thumb
import digital.kete.cadro.design.Toggle
import digital.kete.cadro.design.TopLine
import digital.kete.cadro.design.Type
import digital.kete.cadro.design.clickableQuietly
import digital.kete.cadro.design.palette
import digital.kete.cadro.design.thumbOf
import digital.kete.cadro.domain.Dress
import digital.kete.cadro.domain.Edit
import digital.kete.cadro.domain.Format
import digital.kete.cadro.domain.Project
import digital.kete.cadro.domain.Section
import digital.kete.cadro.domain.TextIssue
import digital.kete.cadro.domain.TextPosition
import digital.kete.cadro.domain.TextStyle
import digital.kete.cadro.domain.shownText
import digital.kete.cadro.domain.textIssue
import digital.kete.cadro.domain.textLimit
import digital.kete.cadro.media.LogoOnVideo
import digital.kete.cadro.media.TextOnVideo
import digital.kete.cadro.ui.LocalTools
import digital.kete.cadro.ui.Page
import digital.kete.cadro.ui.edit
import digital.kete.cadro.ui.long
import digital.kete.cadro.ui.project
import kotlinx.coroutines.launch

private val names = mapOf(TextStyle.BAND to R.string.style_band, TextStyle.CLEAN to R.string.style_clean, TextStyle.LABEL to R.string.style_label, TextStyle.LARGE to R.string.style_large)

/** Every text of the video, one after the other. */
@Composable
fun TextsTab(project: Project, onPlay: () -> Unit, onText: (String) -> Unit, onStyle: () -> Unit, onCaptions: () -> Unit) = Column {
    val tools = LocalTools.current
    LazyColumn(Modifier.weight(1f).imePadding().padding(horizontal = 20.dp)) {
        item("options") {
            Item(
                stringResource(R.string.texts_show), detail = stringResource(if (project.showTexts) R.string.texts_show_on else R.string.texts_show_off),
                trail = { Toggle(project.showTexts, stringResource(R.string.texts_show), { tools.edit(project.id, Edit.ShowTexts(it)) }) },
            )
            Line()
            Item(stringResource(R.string.texts_style), onClick = onStyle, trail = { Quiet(stringResource(names.getValue(project.textStyle))) })
            Line()
            Item(stringResource(R.string.captions), detail = stringResource(R.string.captions_from), onClick = onCaptions)
            Line()
            if (project.sections.isEmpty()) Quiet(stringResource(R.string.texts_empty), Modifier.padding(vertical = 20.dp))
        }
        itemsIndexed(project.sections, { _, s -> s.id }) { i, section ->
            Row(Modifier.fillMaxWidth().padding(vertical = 10.dp).alpha(if (project.showTexts) 1f else .55f), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                val see = stringResource(R.string.texts_see, section.name)
                Box(Modifier.clip(Medium).clickableQuietly { onText(section.id) }.semantics { contentDescription = see }) { Thumb(section, i + 1, Modifier.size(52.dp, 82.dp)) }
                Column(Modifier.weight(1f)) {
                    Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                        Text(section.name, Modifier.weight(1f), style = Type.strong, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Flag(section)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Field(section.text, { tools.edit(project.id, Edit.SetText(section.id, it)) }, stringResource(R.string.texts_of, section.name), Modifier.weight(1f), stringResource(R.string.texts_write), showLabel = false)
                        val top = section.textPosition == TextPosition.TOP
                        IconAction(
                            if (top) Icon.Top else Icon.Bottom, stringResource(if (top) R.string.texts_to_bottom else R.string.texts_to_top, section.name),
                            { tools.edit(project.id, Edit.PlaceText(section.id, if (top) TextPosition.BOTTOM else TextPosition.TOP)) },
                        )
                    }
                }
            }
        }
    }
    if (project.filled.isNotEmpty()) Foot { Action(stringResource(R.string.texts_play), onPlay, Modifier.fillMaxWidth(), Look.PRIMARY, Icon.Play) }
}

@Composable
private fun Flag(section: Section) = when {
    section.textIssue == TextIssue.TO_COMPLETE -> Tag(stringResource(R.string.text_todo), warn = true)
    section.textIssue == TextIssue.TOO_LONG -> Tag(stringResource(R.string.text_long), warn = true)
    section.text.isNotEmpty() -> Figure(stringResource(R.string.text_count, section.text.length, section.textLimit), color = palette.text2)
    else -> Unit
}

/** One text on its real picture, with what social apps cover. */
@Composable
fun TextPage(id: String, sectionId: String, onBack: () -> Unit, onStyle: () -> Unit) {
    val tools = LocalTools.current
    val project = project(id).value ?: return
    val section = project.section(sectionId) ?: return LaunchedEffect(Unit) { onBack() }
    Page(Modifier.imePadding()) {
        TopLine(section.name, onBack, stringResource(R.string.back))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 12.dp)) {
            Frame(section.take?.let { thumbOf(it.shownFile) }, 372.dp, Modifier.align(Alignment.CenterHorizontally), project.format) {
                if (project.format == Format.VERTICAL) Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().size(209.dp, 60.dp).background(Color(0x66000000)), Alignment.Center) {
                    Text(stringResource(R.string.text_zone), Modifier.padding(horizontal = 8.dp), color = Color.White, style = Type.tiny, textAlign = TextAlign.Center)
                }
                TextOnVideo(section.shownText, section.textStyle ?: project.textStyle, section.textPosition, dress = project.dress)
                LogoOnVideo(project.dress)
            }
            Field(section.text, { tools.edit(id, Edit.SetText(sectionId, it)) }, stringResource(R.string.style_word), Modifier.padding(top = 14.dp), stringResource(R.string.texts_write))
            Row(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 12.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Quiet(stringResource(R.string.text_readable, long(section.lengthMs)))
                Flag(section)
            }
            Choice(listOf(TextPosition.TOP to stringResource(R.string.text_top), TextPosition.BOTTOM to stringResource(R.string.text_bottom)), section.textPosition, { tools.edit(id, Edit.PlaceText(sectionId, it)) })
        }
        Foot { SideBySide({ Action(stringResource(R.string.texts_style), onStyle, it, icon = Icon.Text) }) { Action(stringResource(R.string.done), onBack, it, Look.PRIMARY) } }
    }
}

/** Four styles on the person's own picture, for the whole video or one section. */
@Composable
fun StylePage(id: String, sectionId: String?, onBack: () -> Unit) {
    val tools = LocalTools.current
    val project = project(id).value ?: return
    val section = sectionId?.let(project::section) ?: project.filled.firstOrNull { it.shownText.isNotEmpty() } ?: project.sections.firstOrNull()
    var one by rememberSaveable { mutableStateOf(sectionId != null && section?.textStyle != null) }
    var style by rememberSaveable { mutableStateOf((if (sectionId != null) section?.textStyle else null) ?: project.textStyle) }
    val picture = section?.take?.let { thumbOf(it.shownFile) }
    Page {
        TopLine(stringResource(R.string.texts_style), onBack, stringResource(R.string.back))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 12.dp), Arrangement.spacedBy(16.dp)) {
            Frame(picture, 340.dp, Modifier.align(Alignment.CenterHorizontally), project.format) {
                TextOnVideo(section?.shownText?.ifEmpty { null } ?: stringResource(R.string.style_sample), style, section?.textPosition ?: TextPosition.BOTTOM, dress = project.dress)
                LogoOnVideo(project.dress)
            }
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                names.forEach { (each, name) ->
                    Column(Modifier.weight(1f).clip(Medium).selectable(each == style, role = Role.RadioButton) { style = each }, Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
                        Box(Modifier.fillMaxWidth().aspectRatio(9 / 14f).clip(Medium).background(Color(0xFF111111)).border(if (each == style) 2.5.dp else 1.dp, if (each == style) palette.accent else palette.line2, Medium)) {
                            Picture(picture, Modifier.fillMaxSize())
                            StyleSample(each, project.dress)
                        }
                        Text(stringResource(name), Modifier.padding(bottom = 6.dp), style = Type.label)
                    }
                }
            }
            if (sectionId != null) Choice(listOf(false to stringResource(R.string.style_all), true to stringResource(R.string.style_one)), one, { one = it })
        }
        Foot { Action(stringResource(R.string.style_apply), { tools.scope.launch { tools.store.edit(id, Edit.StyleTexts(style, sectionId.takeIf { one })); onBack() } }, Modifier.fillMaxWidth(), Look.PRIMARY) }
    }
}

/** A word large enough to show the style in a small picture. */
@Composable
private fun StyleSample(style: TextStyle, dress: Dress) = TextOnVideo(stringResource(R.string.style_word), style, TextPosition.BOTTOM, Modifier, size = 2.2f, dress = dress)
