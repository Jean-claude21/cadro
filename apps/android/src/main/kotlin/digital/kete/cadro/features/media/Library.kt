package digital.kete.cadro.features.media

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import digital.kete.cadro.R
import digital.kete.cadro.design.Action
import digital.kete.cadro.design.Choice
import digital.kete.cadro.design.Foot
import digital.kete.cadro.design.Icon
import digital.kete.cadro.design.Look
import digital.kete.cadro.design.Medium
import digital.kete.cadro.design.Message
import digital.kete.cadro.design.Picture
import digital.kete.cadro.design.Quiet
import digital.kete.cadro.design.Tag
import digital.kete.cadro.design.TopLine
import digital.kete.cadro.design.Type
import digital.kete.cadro.design.palette
import digital.kete.cadro.design.thumbOf
import digital.kete.cadro.domain.Edit
import digital.kete.cadro.domain.Section
import digital.kete.cadro.domain.TakeKind
import digital.kete.cadro.domain.library
import digital.kete.cadro.domain.reused
import digital.kete.cadro.ui.LocalTools
import digital.kete.cadro.ui.Page
import digital.kete.cadro.ui.short
import kotlinx.coroutines.launch

/** Everything already filmed or imported, in every video. For one section, or to add several at the end. */
@Composable
fun Library(id: String, sectionId: String?, onBack: () -> Unit) {
    val tools = LocalTools.current
    val projects = remember { tools.store.projects }.collectAsStateWithLifecycle(null).value ?: return
    val target = projects.firstOrNull { it.id == id }?.section(sectionId.orEmpty())
    var pictures by rememberSaveable { mutableStateOf(false) }
    var picked by rememberSaveable { mutableStateOf<List<String>>(emptyList()) }
    val all = remember(projects) { library(projects, except = id) }
    val shown = all.filter { (it.take.kind == TakeKind.PICTURE) == pictures }
    Page {
        TopLine(stringResource(R.string.library), onBack, stringResource(R.string.back))
        if (all.isEmpty()) return@Page Column(Modifier.weight(1f).padding(horizontal = 20.dp), Arrangement.Center) { Message(stringResource(R.string.library_none), stringResource(R.string.library_none_text)) }
        Column(Modifier.padding(horizontal = 20.dp), Arrangement.spacedBy(10.dp)) {
            Quiet(stringResource(R.string.library_text))
            Choice(listOf(false to stringResource(R.string.library_videos), true to stringResource(R.string.library_pictures)), pictures, { pictures = it })
        }
        LazyVerticalGrid(GridCells.Adaptive(104.dp), Modifier.weight(1f).padding(horizontal = 20.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(shown, { it.take.id + it.project.id }) { found ->
                val at = picked.indexOf(found.take.id)
                Column(Modifier.clip(Medium).toggleable(at >= 0, role = Role.Checkbox) { on -> picked = if (!on) picked - found.take.id else if (target != null) listOf(found.take.id) else picked + found.take.id }) {
                    Box(Modifier.aspectRatio(3 / 4f).clip(Medium).background(palette.soft).then(if (at >= 0) Modifier.border(3.dp, palette.accent, Medium) else Modifier)) {
                        Picture(thumbOf(found.take.file), Modifier.fillMaxSize())
                        if (at >= 0) Tag("${at + 1}", modifier = Modifier.align(Alignment.TopStart).padding(8.dp))
                        if (!pictures) Tag(short(found.take.keptMs), modifier = Modifier.align(Alignment.BottomStart).padding(8.dp))
                    }
                    Text(found.section.name, Modifier.padding(top = 5.dp), style = Type.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Quiet(found.project.title, oneLine = true)
                }
            }
        }
        Foot {
            Action(stringResource(if (target != null) R.string.library_use else R.string.library_add), {
                val takes = picked.mapNotNull { one -> all.firstOrNull { it.take.id == one } }
                val edits = if (target != null) takes.map { Edit.AddTake(target.id, it.take.reused()) }
                else takes.map { found -> found.take.reused().let { Edit.AddSection(Section(name = found.section.name, plannedMs = it.keptMs, takes = listOf(it), takeId = it.id)) } }
                tools.scope.launch { tools.store.edit(id, *edits.toTypedArray()); onBack() }
            }, Modifier.fillMaxWidth(), Look.PRIMARY, Icon.Check, picked.isNotEmpty())
        }
    }
}
