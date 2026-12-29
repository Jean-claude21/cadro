package digital.kete.cadro.features.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import digital.kete.cadro.R
import digital.kete.cadro.design.Action
import digital.kete.cadro.design.Beside
import digital.kete.cadro.design.Figure
import digital.kete.cadro.design.Glyph
import digital.kete.cadro.design.Icon
import digital.kete.cadro.design.IconAction
import digital.kete.cadro.design.Item
import digital.kete.cadro.design.Line
import digital.kete.cadro.design.Look
import digital.kete.cadro.design.Medium
import digital.kete.cadro.design.Message
import digital.kete.cadro.design.Picture
import digital.kete.cadro.design.Quiet
import digital.kete.cadro.design.Sheet
import digital.kete.cadro.design.Slides
import digital.kete.cadro.design.TopLine
import digital.kete.cadro.design.Type
import digital.kete.cadro.design.thumbOf
import digital.kete.cadro.domain.Entry
import digital.kete.cadro.domain.Project
import digital.kete.cadro.domain.entries
import digital.kete.cadro.domain.version
import digital.kete.cadro.media.LoopingVideo
import digital.kete.cadro.ui.LocalTools
import digital.kete.cadro.ui.date
import digital.kete.cadro.ui.filled
import digital.kete.cadro.ui.short
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun Home(onBlank: () -> Unit, onTemplates: () -> Unit, onText: () -> Unit, onIdeas: () -> Unit, onBrands: () -> Unit, onBatch: () -> Unit, onOpen: (String) -> Unit, onContinue: (String) -> Unit, onSeries: (String) -> Unit) {
    val tools = LocalTools.current
    val projects by remember { tools.store.projects }.collectAsStateWithLifecycle(null)
    var asking by rememberSaveable { mutableStateOf(false) }
    val brands by remember { tools.store.brands }.collectAsStateWithLifecycle(emptyList())
    var brand by rememberSaveable { mutableStateOf<String?>(null) }
    val chosen = brand?.takeIf { id -> brands.any { it.id == id } }
    val list = projects?.filter { chosen == null || it.brandId == chosen } ?: return
    Column(Modifier.fillMaxSize()) {
        TopLine(stringResource(R.string.home_title)) { IconAction(Icon.Folder, stringResource(R.string.brands), onBrands); IconAction(Icon.Pen, stringResource(R.string.ideas), onIdeas) }
        if (brands.isNotEmpty() && projects.orEmpty().isNotEmpty()) Slides(listOf(null to stringResource(R.string.brand_all)) + brands.map { it.id to it.name }, chosen, { brand = it }, Modifier.padding(horizontal = 20.dp).padding(bottom = 8.dp))
        if (list.isEmpty() && chosen != null) Column(Modifier.weight(1f).padding(horizontal = 20.dp), Arrangement.Center) { Quiet(stringResource(R.string.brand_no_video)) }
        else if (list.isEmpty()) {
            Column(Modifier.weight(1f).padding(horizontal = 20.dp), Arrangement.Center) {
                Message(stringResource(R.string.home_empty_title), stringResource(R.string.home_empty_text))
                Column(Modifier.padding(top = 20.dp), Arrangement.spacedBy(8.dp)) {
                    Action(stringResource(R.string.home_film_now), onBlank, Modifier.fillMaxWidth(), Look.PRIMARY, Icon.Camera)
                    Action(stringResource(R.string.home_choose_template), onTemplates, Modifier.fillMaxWidth(), icon = Icon.Layers)
                    Action(stringResource(R.string.import_title), onText, Modifier.fillMaxWidth(), icon = Icon.Text)
                }
            }
        } else {
            val best = list.firstOrNull { it.series == null && (it.isComplete || it.export != null) }
            LazyColumn(Modifier.weight(1f).padding(horizontal = 20.dp)) {
                if (best != null) item(best.id) { Hero(best) { onOpen(best.id) } }
                items(entries(list.filter { it.id != best?.id }), { it.id }) { entry ->
                    Column(Modifier.animateItem()) { when (entry) { is Entry.One -> Row(entry.project, onOpen, onContinue); is Entry.Many -> Many(entry) { onSeries(entry.id) } }; Line() }
                }
            }
            Action(stringResource(R.string.home_new), { asking = true }, Modifier.fillMaxWidth().padding(20.dp, 12.dp), Look.PRIMARY, Icon.Plus)
        }
    }
    if (asking) Sheet({ asking = false }) {
        Text(stringResource(R.string.home_new), Modifier.padding(bottom = 8.dp), style = Type.title)
        Item(stringResource(R.string.new_blank), detail = stringResource(R.string.new_blank_text), icon = Icon.Camera, onClick = { asking = false; onBlank() }, minHeight = 76.dp)
        Line()
        Item(stringResource(R.string.home_choose_template), detail = stringResource(R.string.new_template_text), icon = Icon.Layers, onClick = { asking = false; onTemplates() }, minHeight = 76.dp)
        Line()
        Item(stringResource(R.string.import_title), detail = stringResource(R.string.import_home), icon = Icon.Text, onClick = { asking = false; onText() }, minHeight = 76.dp)
        Line()
        Item(stringResource(R.string.batch), detail = stringResource(R.string.batch_home), icon = Icon.Film, onClick = { asking = false; onBatch() }, minHeight = 76.dp)
    }
}

/** The latest finished video, playing once it is exported. */
@Composable
private fun Hero(project: Project, onClick: () -> Unit) {
    val context = LocalContext.current
    // The exported file may have been erased from the gallery since.
    val film by produceState<android.net.Uri?>(null, project.export) {
        value = withContext(Dispatchers.IO) { project.export?.uri?.toUri()?.takeIf { runCatching { context.contentResolver.openFileDescriptor(it, "r")?.close() }.isSuccess } }
    }
    Box(Modifier.padding(vertical = 4.dp).fillMaxWidth().height(360.dp).clip(Medium).background(Color(0xFF111111)).clickable(role = Role.Button, onClick = onClick)) {
        Picture(project.filled.firstOrNull()?.take?.let { thumbOf(it.shownFile) }, Modifier.fillMaxSize(), large = true)
        film?.let { LoopingVideo(it) }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(.55f to Color.Transparent, 1f to Color(0xE0000000))))
        Row(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(16.dp, 14.dp), verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Text(project.title, color = Color.White, style = Type.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(stringResource(if (film != null) R.string.home_ready else R.string.home_complete), color = Color.White, style = Type.small)
            }
            Figure(short(project.version().filledMs), color = Color.White)
        }
    }
}

@Composable
private fun Row(project: Project, onOpen: (String) -> Unit, onContinue: (String) -> Unit) = Beside(
    act = if (!project.isComplete && project.export == null) ({ Action(stringResource(R.string.home_continue), { onContinue(project.id) }, look = Look.SMALL) }) else null,
) { place ->
    Row(place.clip(Medium).clickable(role = Role.Button) { onOpen(project.id) }.heightIn(min = 66.dp), Arrangement.spacedBy(11.dp), Alignment.CenterVertically) {
        Picture(project.filled.firstOrNull()?.take?.let { thumbOf(it.shownFile) }, Modifier.size(52.dp, 66.dp).clip(Medium))
        Column(Modifier.weight(1f)) {
            Text(project.title, style = Type.strong, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Quiet(project.export?.let { stringResource(R.string.home_exported, date(it.at)) } ?: filled(project))
        }
        if (project.isComplete || project.export != null) Glyph(Icon.Chevron, 18.dp)
    }
}

/** A whole series on one line. */
@Composable
private fun Many(entry: Entry.Many, onClick: () -> Unit) = Item(
    entry.series.name, detail = pluralStringResource(R.plurals.series_done, entry.done, entry.done, entry.projects.size),
    lead = { Picture(entry.projects.firstNotNullOfOrNull { it.filled.firstOrNull()?.take }?.let { thumbOf(it.shownFile) }, Modifier.size(52.dp, 66.dp).clip(Medium)) },
    trail = { Glyph(Icon.Chevron, 18.dp) }, minHeight = 66.dp, onClick = onClick,
)
