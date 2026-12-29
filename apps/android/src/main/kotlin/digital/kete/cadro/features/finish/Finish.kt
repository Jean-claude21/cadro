package digital.kete.cadro.features.finish

import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import digital.kete.cadro.R
import digital.kete.cadro.design.Action
import digital.kete.cadro.design.Band
import digital.kete.cadro.design.Field
import digital.kete.cadro.design.Figure
import digital.kete.cadro.design.Foot
import digital.kete.cadro.design.Frame
import digital.kete.cadro.design.Glyph
import digital.kete.cadro.design.Heading
import digital.kete.cadro.design.Icon
import digital.kete.cadro.design.IconAction
import digital.kete.cadro.design.Item
import digital.kete.cadro.design.Line
import digital.kete.cadro.design.Look
import digital.kete.cadro.design.Medium
import digital.kete.cadro.design.Message
import digital.kete.cadro.design.Quiet
import digital.kete.cadro.design.Rhythm
import digital.kete.cadro.design.SideBySide
import digital.kete.cadro.design.Thumb
import digital.kete.cadro.design.Toggle
import digital.kete.cadro.design.TopLine
import digital.kete.cadro.design.Type
import digital.kete.cadro.design.palette
import digital.kete.cadro.design.thumbOf
import digital.kete.cadro.domain.Control
import digital.kete.cadro.domain.Format
import digital.kete.cadro.domain.Part
import digital.kete.cadro.domain.Project
import digital.kete.cadro.domain.SECOND
import digital.kete.cadro.domain.SoundRole
import digital.kete.cadro.domain.Template
import digital.kete.cadro.domain.TextIssue
import digital.kete.cadro.domain.Verdict
import digital.kete.cadro.domain.controls
import digital.kete.cadro.domain.of
import digital.kete.cadro.domain.shownText
import digital.kete.cadro.domain.textIssue
import digital.kete.cadro.domain.varies
import digital.kete.cadro.domain.version
import digital.kete.cadro.domain.versions
import digital.kete.cadro.exports.ExportState
import digital.kete.cadro.media.LogoOnVideo
import digital.kete.cadro.media.TextOnVideo
import digital.kete.cadro.ui.LocalTools
import digital.kete.cadro.ui.Page
import digital.kete.cadro.ui.locale
import digital.kete.cadro.ui.long
import digital.kete.cadro.ui.number
import digital.kete.cadro.ui.project
import digital.kete.cadro.ui.short
import kotlinx.coroutines.launch

/** Where finishing can lead. */
interface FinishPaths {
    fun back()
    fun home()
    fun sound()
    fun text(section: String)
    fun adjust(section: String)
    fun film()
    fun saveAsTemplate()
    fun captions()
    fun asks()
    fun post()
}

/** Export, from the choice to the share. The page follows the export, wherever it was started from. */
@Composable
fun Finish(id: String, paths: FinishPaths) {
    val tools = LocalTools.current
    val project = project(id).value ?: return
    val state by tools.exports.state.collectAsStateWithLifecycle()
    var asked by rememberSaveable { mutableStateOf(false) }
    var without by rememberSaveable { mutableStateOf<List<String>>(emptyList()) }
    val start = { withTexts: Boolean -> asked = true; tools.exports.start(project, withTexts, without.toSet()) }
    when (val now = state) {
        is ExportState.Running -> if (now.projectId == id) return Working(project, now)
        is ExportState.Done -> if (now.projectId == id && now.export.uri == project.export?.uri) return Ready(project, paths)
        is ExportState.Failed -> if (now.projectId == id && asked) return Stopped(project, now, paths) { start(now.withTexts) }
        is ExportState.Pieces, ExportState.Idle -> Unit
    }
    Choose(project, state, paths, without, { without = it }, start)
}

@Composable
private fun Choose(whole: Project, state: ExportState, paths: FinishPaths, without: List<String>, onWithout: (List<String>) -> Unit, onStart: (Boolean) -> Unit) {
    val tools = LocalTools.current
    val busy = state is ExportState.Running
    var pieces by rememberSaveable { mutableStateOf(false) }
    val project = remember(whole) { whole.version() }
    val count = if (whole.varies) whole.versions(without.toSet()).size else 1
    var texts by rememberSaveable { mutableStateOf(project.showTexts) }
    val first = project.filled.firstOrNull { it.shownText.isNotEmpty() } ?: project.filled.firstOrNull() ?: return LaunchedEffect(Unit) { paths.back() }
    // Old phones need a right to write in the gallery; recent ones, to show a notification. Only the first one is needed.
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted -> if (granted || !tools.gallery.needsPermission) { if (pieces) tools.exports.startPieces(whole) else onStart(texts) } }
    val context = LocalContext.current
    fun go(apart: Boolean) {
        pieces = apart
        when {
            tools.gallery.needsPermission -> ask.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            Build.VERSION.SDK_INT >= 33 && !NotificationManagerCompat.from(context).areNotificationsEnabled() -> ask.launch(Manifest.permission.POST_NOTIFICATIONS)
            apart -> tools.exports.startPieces(whole)
            else -> onStart(texts)
        }
    }
    Page {
        TopLine(stringResource(R.string.video_export), paths::back, stringResource(R.string.back))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 16.dp)) {
            SideBySide({ Option(texts, stringResource(R.string.export_with), it, { texts = true }) { Preview(project, first.shownText.ifEmpty { stringResource(R.string.style_word) }) } }, always = true) {
                Option(!texts, stringResource(R.string.export_without), it, { texts = false }) { Preview(project, "") }
            }
            if (whole.varies) listOf(Part.START to R.string.part_starts, Part.END to R.string.part_ends).forEach { (part, title) ->
                val choices = whole.of(part).filter { it.take != null }
                if (choices.size > 1) Heading(stringResource(title))
                if (choices.size > 1) choices.forEachIndexed { i, section ->
                    if (i > 0) Line()
                    Item(section.name, lead = { Thumb(section, i + 1, Modifier.size(38.dp, 48.dp), badge = false) }, trail = { Toggle(section.id !in without, section.name, { on -> onWithout(if (on) without - section.id else without + section.id) }) })
                }
            }
            Column(Modifier.padding(top = 14.dp)) {
                Item(stringResource(R.string.export_length), bold = false, minHeight = 48.dp, trail = { Figure(short(project.filledMs)) })
                Line()
                Item(stringResource(if (project.format == Format.VERTICAL) R.string.export_format else R.string.export_format_wide), bold = false, minHeight = 48.dp, trail = { Figure(stringResource(if (project.format == Format.VERTICAL) R.string.export_size else R.string.export_size_wide)) })
                Line()
                val heard = listOfNotNull(
                    stringResource(R.string.export_recorded).takeIf { project.filled.any { it.take!!.hasSound && !it.muted } },
                    stringResource(R.string.export_voice).takeIf { project.sound(SoundRole.VOICE) != null },
                    stringResource(R.string.export_music).takeIf { project.sound(SoundRole.MUSIC) != null },
                )
                Item(stringResource(R.string.sound), bold = false, minHeight = 48.dp, onClick = paths::sound, trail = { Quiet(heard.joinToString(", ").ifEmpty { stringResource(R.string.sound_off) }) })
            }
            Controls(whole, without, texts, paths)
            Review(whole, texts, paths)
            Heading(stringResource(R.string.pieces_title))
            val sent = state as? ExportState.Pieces
            Item(
                stringResource(R.string.pieces),
                detail = if (sent?.projectId == whole.id) pluralStringResource(R.plurals.pieces_done, sent.count, sent.count) else if (pieces && state is ExportState.Failed && state.projectId == whole.id) stringResource(R.string.export_failed_title) else stringResource(R.string.pieces_text),
                icon = Icon.Layers, trail = { Action(stringResource(R.string.pieces_go), { go(true) }, look = Look.SMALL, enabled = !busy) },
            )
        }
        Foot {
            if (busy) Quiet(stringResource(R.string.export_busy))
            if (count == 0) Quiet(stringResource(R.string.versions_none))
            Action(if (whole.varies) pluralStringResource(R.plurals.export_versions, count, count) else stringResource(R.string.export_start), { go(false) }, Modifier.fillMaxWidth(), Look.PRIMARY, enabled = !busy && count > 0)
        }
    }
}

@Composable
private fun Option(on: Boolean, label: String, modifier: Modifier, onPick: () -> Unit, picture: @Composable () -> Unit) = Column(
    modifier.clip(Medium).border(if (on) 2.5.dp else 1.dp, if (on) palette.accent else palette.line2, Medium).selectable(on, role = Role.RadioButton, onClick = onPick).padding(12.dp),
    Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally,
) { picture(); Text(label, style = Type.label, textAlign = TextAlign.Center) }

@Composable
private fun Preview(project: Project, text: String, height: Int = 170) {
    val section = project.filled.firstOrNull { it.shownText.isNotEmpty() } ?: project.filled.first()
    Frame(section.take?.let { thumbOf(it.shownFile) }, height.dp, format = project.format) { if (text.isNotEmpty()) TextOnVideo(text, section.textStyle ?: project.textStyle, section.textPosition, dress = project.dress); LogoOnVideo(project.dress) }
}

/** The video against what was asked for. It never blocks. */
@Composable
private fun Controls(whole: Project, without: List<String>, texts: Boolean, paths: FinishPaths) {
    // Every version leaves: the worst one counts.
    val controls = remember(whole, without, texts) {
        val versions = (if (whole.varies) whole.versions(without.toSet()).map { it.project } else listOf(whole.version())).map { it.copy(showTexts = texts).controls() }
        versions.firstOrNull().orEmpty().indices.map { i -> versions.map { it[i] }.maxBy { listOf(Verdict.GOOD, Verdict.UNSURE, Verdict.WRONG).indexOf(it.verdict) } }
    }
    if (controls.isEmpty()) return
    Heading(stringResource(R.string.control))
    controls.forEachIndexed { i, control ->
        if (i > 0) Line()
        val good = control.verdict == Verdict.GOOD
        val lead: @Composable () -> Unit = { Glyph(if (good) Icon.Check else if (control.verdict == Verdict.WRONG) Icon.Alert else Icon.Eye, 22.dp) }
        when (control) {
            is Control.Length -> Item(
                stringResource(if (good) R.string.control_length_good else if (control.lengthMs > (control.maxSeconds ?: Int.MAX_VALUE) * SECOND) R.string.control_length_over else R.string.control_length_under), bold = false, lead = lead,
                detail = stringResource(R.string.control_length, short(control.lengthMs), control.maxSeconds?.let { most -> control.minSeconds?.let { stringResource(R.string.brief_between, it, most) } ?: stringResource(R.string.brief_most, most) }.orEmpty()), onClick = if (good) null else paths::film,
            )
            is Control.Sentence -> Item(
                control.text, bold = false, lead = lead, detail = stringResource(when (control.verdict) { Verdict.GOOD -> R.string.control_said; Verdict.WRONG -> R.string.control_unsaid; Verdict.UNSURE -> R.string.control_unsure }),
                onClick = if (good) null else paths::captions,
            )
            is Control.Asks -> Item(if (good) stringResource(R.string.control_asks_good) else pluralStringResource(R.plurals.control_asks, control.left, control.left), bold = false, lead = lead, onClick = paths::asks)
        }
    }
}

/** What deserves a look. It never blocks. */
@Composable
private fun Review(project: Project, texts: Boolean, paths: FinishPaths) {
    val empty = project.sections.size - project.filled.size
    val list = buildList<Pair<String, () -> Unit>> {
        if (empty > 0) add(pluralStringResource(R.plurals.export_to_fill, empty, empty) to paths::film)
        project.filled.forEach { section ->
            if (section.overMs >= SECOND / 2) add(stringResource(R.string.export_over, section.name, number(section.overMs, locale())) to { paths.adjust(section.id) })
            if (texts && section.textIssue == TextIssue.TO_COMPLETE) add(stringResource(R.string.export_todo, section.name) to { paths.text(section.id) })
            if (texts && section.textIssue == TextIssue.TOO_LONG) add(stringResource(R.string.export_long, section.name, number(section.lengthMs, locale())) to { paths.text(section.id) })
        }
    }
    if (list.isEmpty()) return
    Heading(stringResource(R.string.export_review))
    list.forEachIndexed { i, (text, open) -> if (i > 0) Line(); Item(text, icon = Icon.Alert, bold = false, minHeight = 52.dp, onClick = open) }
}

@Composable
private fun Working(project: Project, state: ExportState.Running) {
    val percent = state.percent
    val tools = LocalTools.current
    val told = NotificationManagerCompat.from(LocalContext.current).areNotificationsEnabled()
    Page {
        Column(Modifier.weight(1f).padding(horizontal = 20.dp), Arrangement.Center) {
            Message(stringResource(R.string.exporting_title))
            Band(project.filled, Modifier.padding(top = 22.dp, bottom = 10.dp), 80.dp)
            Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(palette.softer)) { Box(Modifier.fillMaxWidth(percent / 100f).fillMaxHeight().background(palette.accent)) }
            if (state.of > 1) Text(stringResource(R.string.exporting_n, state.at, state.of), Modifier.padding(top = 12.dp), style = Type.strong)
            Figure(stringResource(R.string.percent, percent), Modifier.padding(top = 10.dp).semantics { liveRegion = LiveRegionMode.Polite })
            Quiet(stringResource(if (told) R.string.exporting_text else R.string.exporting_text_quiet), Modifier.padding(top = 14.dp))
        }
        Foot { Action(stringResource(R.string.exporting_cancel), tools.exports::cancel, Modifier.fillMaxWidth(), Look.GHOST) }
    }
}

@Composable
private fun Ready(project: Project, paths: FinishPaths) {
    val context = LocalContext.current
    val export = project.export ?: return
    Page {
        TopLine("", right = { IconAction(Icon.Close, stringResource(R.string.close), paths::home) })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            val section = project.filled.firstOrNull { it.shownText.isNotEmpty() }
            Box(contentAlignment = Alignment.Center) {
                Preview(project, if (export.withTexts) section?.shownText.orEmpty() else "", 380)
                IconAction(Icon.Play, stringResource(R.string.export_open), { context.open(export.uri) }, dark = true)
            }
            val all = listOf(export) + project.exports
            Text(if (all.size > 1) pluralStringResource(R.plurals.export_done_many, all.size, all.size) else stringResource(R.string.export_done_title), Modifier.fillMaxWidth().padding(top = 18.dp), style = Type.big.copy(textAlign = TextAlign.Center))
            Quiet(stringResource(R.string.export_done_text, long(export.lengthMs)), Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 12.dp), align = TextAlign.Center)
            if (all.size > 1) all.forEachIndexed { i, one ->
                if (i > 0) Line()
                Item(one.name.ifEmpty { project.title }, detail = short(one.lengthMs), onClick = { context.open(one.uri) }, chevron = false, trail = { IconAction(Icon.Share, stringResource(R.string.share_one, one.name), { context.share(listOf(one.uri)) }) })
            }
        }
        Foot {
            Action(stringResource(R.string.share), { context.share((listOf(export) + project.exports).map { it.uri }) }, Modifier.fillMaxWidth(), Look.PRIMARY, Icon.Share)
            Action(stringResource(R.string.post), paths::post, Modifier.fillMaxWidth(), icon = Icon.Text)
            Action(stringResource(R.string.options_template), paths::saveAsTemplate, Modifier.fillMaxWidth(), icon = Icon.Layers)
        }
    }
}

internal fun Context.open(uri: String) { runCatching { startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri.toUri(), "video/mp4").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)) } }

private fun Context.share(uris: List<String>) {
    val all = uris.map { it.toUri() }
    val send = (if (all.size == 1) Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, all[0]) else Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(all)))
        .setType("video/mp4").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    send.clipData = android.content.ClipData.newRawUri("", all[0]).apply { all.drop(1).forEach { addItem(android.content.ClipData.Item(it)) } }
    startActivity(Intent.createChooser(send, null))
}

@Composable
private fun Stopped(project: Project, state: ExportState.Failed, paths: FinishPaths, onRetry: () -> Unit) {
    val tools = LocalTools.current
    Page {
        TopLine("", paths::back, stringResource(R.string.back))
        Column(Modifier.weight(1f).padding(horizontal = 20.dp), Arrangement.Center) {
            Message(stringResource(R.string.export_failed_title), stringResource(if (state.space) R.string.export_failed_space else R.string.export_failed_text))
            Band(project.filled, Modifier.padding(top = 20.dp), 80.dp)
        }
        Foot {
            if (state.space) Action(stringResource(R.string.film_erase_old), { tools.scope.launch { tools.store.dropOldTakes(); onRetry() } }, Modifier.fillMaxWidth(), Look.PRIMARY)
            else Action(stringResource(R.string.film_try_again), onRetry, Modifier.fillMaxWidth(), Look.PRIMARY)
            Action(stringResource(R.string.denied_back), paths::back, Modifier.fillMaxWidth(), Look.GHOST)
        }
    }
}

/** Keeps the structure for next time. */
@Composable
fun SaveTemplate(id: String, onBack: () -> Unit, onSaved: () -> Unit) {
    val tools = LocalTools.current
    val project = project(id).value ?: return
    var name by rememberSaveable { mutableStateOf(project.title) }
    var tips by rememberSaveable { mutableStateOf(true) }
    var texts by rememberSaveable { mutableStateOf(true) }
    var look by rememberSaveable { mutableStateOf(true) }
    val template = Template.from(project, name.trim(), tips, texts, look)
    Page {
        TopLine(stringResource(R.string.options_template), onBack, stringResource(R.string.back))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Field(name, { name = it }, stringResource(R.string.template_name))
            Rhythm(template.steps.map { it.seconds }, Modifier.padding(top = 16.dp, bottom = 8.dp), 40.dp)
            Quiet(stringResource(R.string.summary, pluralStringResource(R.plurals.sections_count, template.steps.size, template.steps.size), short(template.seconds(false) * SECOND)))
            Item(stringResource(R.string.template_keep_tips), Modifier.padding(top = 12.dp), detail = stringResource(R.string.template_keep_tips_text), trail = { Toggle(tips, stringResource(R.string.template_keep_tips), { tips = it }) })
            Line()
            Item(stringResource(R.string.template_keep_texts), detail = stringResource(R.string.template_keep_texts_text), trail = { Toggle(texts, stringResource(R.string.template_keep_texts), { texts = it }) })
            Line()
            Item(stringResource(R.string.template_keep_look), detail = stringResource(R.string.template_keep_look_text), trail = { Toggle(look, stringResource(R.string.template_keep_look), { look = it }) })
        }
        Foot { Action(stringResource(R.string.template_save), { tools.scope.launch { tools.store.save(template); onSaved() } }, Modifier.fillMaxWidth(), Look.PRIMARY, enabled = name.isNotBlank()) }
    }
}
