package digital.kete.cadro.features.video

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import digital.kete.cadro.R
import digital.kete.cadro.design.Action
import digital.kete.cadro.design.Ask
import digital.kete.cadro.design.Band
import digital.kete.cadro.design.Beside
import digital.kete.cadro.design.Choice
import digital.kete.cadro.design.Field
import digital.kete.cadro.design.Foot
import digital.kete.cadro.design.Heading
import digital.kete.cadro.design.Icon
import digital.kete.cadro.design.IconAction
import digital.kete.cadro.design.Item
import digital.kete.cadro.design.Line
import digital.kete.cadro.design.Look
import digital.kete.cadro.design.Medium
import digital.kete.cadro.design.Pick
import digital.kete.cadro.design.Quiet
import digital.kete.cadro.design.Sheet
import digital.kete.cadro.design.SideBySide
import digital.kete.cadro.design.Tabs
import digital.kete.cadro.design.Tag
import digital.kete.cadro.design.Thumb
import digital.kete.cadro.design.Toast
import digital.kete.cadro.design.TopLine
import digital.kete.cadro.design.Type
import digital.kete.cadro.domain.Brand
import digital.kete.cadro.domain.Edit
import digital.kete.cadro.domain.Format
import digital.kete.cadro.domain.News
import digital.kete.cadro.domain.Part
import digital.kete.cadro.domain.Project
import digital.kete.cadro.domain.SECOND
import digital.kete.cadro.domain.Section
import digital.kete.cadro.domain.Transition
import digital.kete.cadro.domain.varies
import digital.kete.cadro.domain.version
import digital.kete.cadro.domain.versions
import digital.kete.cadro.ui.LocalTools
import digital.kete.cadro.ui.Page
import digital.kete.cadro.ui.Rules
import digital.kete.cadro.ui.TimeStepper
import digital.kete.cadro.ui.about
import digital.kete.cadro.ui.edit
import digital.kete.cadro.ui.filled
import digital.kete.cadro.ui.locale
import digital.kete.cadro.ui.long
import digital.kete.cadro.ui.number
import digital.kete.cadro.ui.project
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Where the video page can lead. */
interface VideoPaths {
    fun back()
    fun play()
    fun export()
    fun film(section: String? = null, blank: Boolean = false)
    fun addMedia()
    fun fill(section: String)
    fun library(section: String? = null)
    fun adjust(section: Section)
    fun saveAsTemplate()
    fun brand(id: String)
    fun asks()
    fun post()
}

/** One video on one page: its plan, its progress and its assembly. Texts and sound are given by their own features.
 * [asked]: the tab another screen wants, -1 for none. */
@Composable
fun Video(id: String, paths: VideoPaths, asked: Int, onAsked: () -> Unit, texts: @Composable (Project) -> Unit, sound: @Composable (Project) -> Unit) {
    val tools = LocalTools.current
    val project = project(id).value ?: return
    var tab by rememberSaveable { mutableStateOf(0) }
    LaunchedEffect(asked) { if (asked >= 0) { tab = asked; onAsked() } }
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    var menu by rememberSaveable { mutableStateOf("") }
    var deleted by rememberSaveable { mutableStateOf(false) }
    val some = project.filled.isNotEmpty()
    Page {
        TopLine("", { paths.back() }, stringResource(R.string.back)) {
            if (some) {
                IconAction(Icon.Play, stringResource(R.string.video_play), paths::play)
                IconAction(Icon.Upload, stringResource(R.string.video_export), paths::export)
            }
            IconAction(Icon.More, stringResource(R.string.video_options), { menu = "options" })
        }
        Text(project.title, Modifier.padding(horizontal = 20.dp).semantics { heading() }, style = Type.page, maxLines = 2, overflow = TextOverflow.Ellipsis)
        project.news?.let { Prepared(it, { tools.scope.launch { tools.store.undo(id) } }) { tools.edit(id, Edit.Announce(null)) } }
        Tabs(listOf(stringResource(R.string.sections), stringResource(R.string.texts), stringResource(R.string.sound)), tab) { tab = it }
        Box(Modifier.weight(1f)) {
            when (tab) {
                0 -> Column { Sections(project, Modifier.weight(1f), { menu = "transition" }) { open = it }; SectionsFoot(project, paths) { menu = "add" } }
                1 -> texts(project)
                else -> sound(project)
            }
            if (deleted) {
                LaunchedEffect(project.sections.size) { delay(6_000); deleted = false }
                Toast(stringResource(R.string.section_deleted), stringResource(R.string.cancel), { deleted = false; tools.scope.launch { tools.store.undo(id) } }, Modifier.align(Alignment.BottomCenter).padding(20.dp, 88.dp))
            }
        }
    }
    val section = open?.let(project::section)
    when {
        section != null -> SectionSheet(project, section, paths, { open = null }) { open = null; tools.scope.launch { tools.store.edit(id, Edit.RemoveSection(section.id)); deleted = true } }
        menu == "add" -> AddSheet({ menu = "" }, { menu = ""; paths.film(blank = true) }, { menu = ""; paths.addMedia() }, { menu = ""; paths.library() }) { name ->
            menu = ""
            tools.scope.launch {
                val added = Section(name = name, plannedMs = tools.settings.get().newSection * SECOND)
                tools.store.edit(id, Edit.AddSection(added))
                open = added.id
            }
        }
        menu == "options" -> OptionsSheet(project, { menu = "" }, { menu = ""; paths.saveAsTemplate() }, { menu = "brief" }, { menu = "brand" }, { menu = ""; paths.asks() }, { menu = ""; paths.post() }) { menu = "delete" }
        menu == "transition" -> TransitionSheet(project) { menu = "" }
        menu == "brand" -> BrandSheet(project, { menu = "" }) { menu = ""; paths.brand(it) }
        menu == "brief" && project.brief != null -> Sheet({ menu = "" }) {
            Text(stringResource(R.string.brief), Modifier.padding(bottom = 10.dp), style = Type.title)
            Rules(project.brief!!)
            Heading(stringResource(R.string.brief_whole))
            Text(project.brief!!.text, Modifier.padding(bottom = 10.dp), style = Type.body)
        }
        menu == "delete" -> Ask(stringResource(R.string.delete_title, project.title), stringResource(R.string.delete_text), { menu = "" }) {
            Action(stringResource(R.string.keep), { menu = "" }, Modifier.fillMaxWidth())
            Action(stringResource(R.string.delete), { menu = ""; paths.back(); tools.scope.launch { tools.store.delete(id) } }, Modifier.fillMaxWidth(), Look.BAD)
        }
    }
}

/** Somebody else changed this video: who, and how to take it back. */
@Composable
private fun Prepared(news: News, onUndo: () -> Unit, onSeen: () -> Unit) = Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 6.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
    Column(Modifier.weight(1f)) {
        Text(stringResource(if (news.made) R.string.news_made else R.string.news_changed, news.author), style = Type.label)
        if (news.lost > 0) Quiet(pluralStringResource(R.plurals.news_lost, news.lost, news.lost))
    }
    if (!news.made) Action(stringResource(R.string.cancel), onUndo, look = Look.SMALL)
    IconAction(Icon.Close, stringResource(R.string.news_seen), onSeen)
}

@Composable
private fun Sections(project: Project, modifier: Modifier, onTransition: () -> Unit, onOpen: (String) -> Unit) = LazyColumn(modifier.padding(horizontal = 20.dp)) {
    item("summary") {
        Column(Modifier.padding(top = 14.dp, bottom = 6.dp), Arrangement.spacedBy(8.dp)) {
            val count = if (project.filled.isEmpty() || project.isComplete) pluralStringResource(R.plurals.sections_count, project.sections.size, project.sections.size) else filled(project)
            Quiet(stringResource(R.string.summary, count, long(project.version().totalMs)))
            val versions = project.versions().size
            if (project.varies && versions > 1) Quiet(pluralStringResource(R.plurals.versions, versions, versions))
            Band(project, height = 24.dp, now = project.nextToFill()?.id)
        }
    }
    itemsIndexed(project.sections, { _, s -> s.id }) { i, section ->
        Column(Modifier.animateItem()) {
            val opens = i == 0 || project.sections[i - 1].part != section.part
            if (opens && project.sections.any { it.part != Part.CORE }) Heading(stringResource(when (section.part) { Part.START -> R.string.part_starts; Part.CORE -> R.string.part_core; Part.END -> R.string.part_ends }), first = i == 0)
            else if (i > 0) Line()
            Beside(act = { TimeStepper(project.id, section) }) { place ->
                Row(place.clip(Medium).clickable(role = Role.Button) { onOpen(section.id) }.heightIn(min = 66.dp), Arrangement.spacedBy(11.dp), Alignment.CenterVertically) {
                    Thumb(section, i + 1)
                    Column(Modifier.weight(1f)) {
                        Text(section.name, style = Type.strong, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (section.overMs >= SECOND / 2) Tag(stringResource(R.string.section_over, number(section.overMs, locale())), warn = true) else Quiet(about(section))
                    }
                }
            }
        }
    }
    if (project.sections.size > 1) item("transition") {
        Line()
        Item(stringResource(R.string.transition), detail = transitionName(project.transition), icon = Icon.Film, onClick = onTransition, minHeight = 66.dp)
    }
}

@Composable
private fun transitionName(transition: Transition) = stringResource(when (transition) { Transition.CUT -> R.string.transition_cut; Transition.FADE -> R.string.transition_fade; Transition.FLASH -> R.string.transition_flash; Transition.ZOOM -> R.string.transition_zoom })

@Composable
private fun TransitionSheet(project: Project, onClose: () -> Unit) = Sheet(onClose) {
    val tools = LocalTools.current
    Text(stringResource(R.string.transition), Modifier.padding(bottom = 6.dp), style = Type.title)
    Transition.entries.forEachIndexed { i, each ->
        if (i > 0) Line()
        Pick(project.transition == each, transitionName(each), stringResource(when (each) { Transition.CUT -> R.string.transition_cut_text; Transition.FADE -> R.string.transition_fade_text; Transition.FLASH -> R.string.transition_flash_text; Transition.ZOOM -> R.string.transition_zoom_text })) { tools.edit(project.id, Edit.SetTransition(each)) }
    }
}

/** Puts the video in a folder. It takes the look of the brand at once. */
@Composable
private fun BrandSheet(project: Project, onClose: () -> Unit, onOpen: (String) -> Unit) = Sheet(onClose) {
    val tools = LocalTools.current
    val brands by remember { tools.store.brands }.collectAsStateWithLifecycle(emptyList())
    var name by rememberSaveable { mutableStateOf("") }
    Text(stringResource(R.string.brand), Modifier.padding(bottom = 6.dp), style = Type.title)
    Pick(project.brandId == null, stringResource(R.string.brand_none)) { tools.edit(project.id, Edit.SetBrand(null)) }
    brands.forEach { brand -> Line(); Pick(project.brandId == brand.id, brand.name) { tools.edit(project.id, Edit.SetBrand(brand)) } }
    Field(name, { name = it }, stringResource(R.string.brand_new), Modifier.padding(top = 12.dp), stringResource(R.string.brand_name), maxLength = 60)
    Action(stringResource(R.string.brand_create), {
        val brand = Brand(name = name.trim(), createdAt = System.currentTimeMillis())
        tools.scope.launch { tools.store.save(brand); tools.store.edit(project.id, Edit.SetBrand(brand)); onClose(); onOpen(brand.id) }
    }, Modifier.fillMaxWidth().padding(top = 10.dp), Look.PRIMARY, enabled = name.isNotBlank())
}

@Composable
private fun SectionsFoot(project: Project, paths: VideoPaths, onAdd: () -> Unit) = Foot {
    SideBySide({ Action(stringResource(R.string.video_add), onAdd, it, icon = Icon.Plus) }) {
        if (project.isComplete) Action(stringResource(R.string.video_export), paths::export, it, Look.PRIMARY)
        else Action(stringResource(if (project.filled.isEmpty()) R.string.video_film else R.string.home_continue), { paths.film() }, it, Look.PRIMARY, Icon.Camera)
    }
}

@Composable
private fun AddSheet(onClose: () -> Unit, onFilm: () -> Unit, onMedia: () -> Unit, onLibrary: () -> Unit, onEmpty: (String) -> Unit) = Sheet(onClose) {
    Text(stringResource(R.string.add_title), Modifier.padding(bottom = 6.dp), style = Type.title)
    val name = stringResource(R.string.section)
    Item(stringResource(R.string.add_film), detail = stringResource(R.string.add_film_text), icon = Icon.Camera, onClick = onFilm, minHeight = 70.dp)
    Line()
    Item(stringResource(R.string.add_media), detail = stringResource(R.string.add_media_text), icon = Icon.Photo, onClick = onMedia, minHeight = 70.dp)
    Line()
    Item(stringResource(R.string.library), detail = stringResource(R.string.library_add_text), icon = Icon.Film, onClick = onLibrary, minHeight = 70.dp)
    Line()
    Item(stringResource(R.string.add_empty), detail = stringResource(R.string.add_empty_text), icon = Icon.Plus, onClick = { onEmpty(name) }, minHeight = 70.dp)
}

@Composable
private fun OptionsSheet(project: Project, onClose: () -> Unit, onTemplate: () -> Unit, onBrief: () -> Unit, onBrand: () -> Unit, onAsks: () -> Unit, onPost: () -> Unit, onDelete: () -> Unit) = Sheet(onClose) {
    val tools = LocalTools.current
    val copy = stringResource(R.string.copy_of, project.title)
    Field(project.title, { if (it.isNotBlank()) tools.edit(project.id, Edit.Rename(it)) }, stringResource(R.string.options_name), Modifier.padding(bottom = 10.dp))
    val brands by remember { tools.store.brands }.collectAsStateWithLifecycle(emptyList())
    Choice(listOf(Format.VERTICAL to stringResource(R.string.format_vertical), Format.HORIZONTAL to stringResource(R.string.format_horizontal)), project.format, { tools.edit(project.id, Edit.SetFormat(it)) })
    if (project.format == Format.HORIZONTAL) Quiet(stringResource(R.string.format_text), Modifier.padding(top = 6.dp))
    Item(stringResource(R.string.brand), detail = brands.find { it.id == project.brandId }?.name ?: stringResource(R.string.brand_none), icon = Icon.Folder, onClick = onBrand, bold = false, chevron = false)
    Line()
    val left = project.asks.count { !it.done }
    Item(stringResource(R.string.asks), detail = if (left > 0) pluralStringResource(R.plurals.control_asks, left, left) else null, icon = Icon.Hist, onClick = onAsks, bold = false, chevron = false)
    Line()
    Item(stringResource(R.string.post), detail = project.post?.title?.ifEmpty { null }, icon = Icon.Text, onClick = onPost, bold = false, chevron = false)
    Line()
    if (project.sections.isNotEmpty()) Item(stringResource(R.string.options_template), icon = Icon.Layers, onClick = onTemplate, bold = false, chevron = false)
    if (project.brief != null) { Line(); Item(stringResource(R.string.brief), icon = Icon.List, onClick = onBrief, bold = false, chevron = false) }
    Line()
    Item(stringResource(R.string.options_duplicate), icon = Icon.Copy, onClick = { onClose(); tools.scope.launch { tools.store.duplicate(project.id, copy) } }, bold = false, chevron = false)
    Line()
    Item(stringResource(R.string.options_delete), icon = Icon.Trash, onClick = onDelete, bold = false, chevron = false)
}
