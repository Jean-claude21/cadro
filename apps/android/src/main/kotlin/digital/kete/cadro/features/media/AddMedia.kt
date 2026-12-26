package digital.kete.cadro.features.media

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import digital.kete.cadro.R
import digital.kete.cadro.Tools
import digital.kete.cadro.design.Action
import digital.kete.cadro.design.Chips
import digital.kete.cadro.design.Foot
import digital.kete.cadro.design.Icon
import digital.kete.cadro.design.Item
import digital.kete.cadro.design.Look
import digital.kete.cadro.design.Medium
import digital.kete.cadro.design.Picture
import digital.kete.cadro.design.Quiet
import digital.kete.cadro.design.Tag
import digital.kete.cadro.design.Toggle
import digital.kete.cadro.design.TopLine
import digital.kete.cadro.design.Type
import digital.kete.cadro.design.palette
import digital.kete.cadro.design.thumbOf
import digital.kete.cadro.domain.Edit
import digital.kete.cadro.domain.SECOND
import digital.kete.cadro.domain.Take
import digital.kete.cadro.domain.TakeKind
import digital.kete.cadro.domain.spread
import digital.kete.cadro.ui.LocalTools
import digital.kete.cadro.ui.Page
import digital.kete.cadro.ui.long
import digital.kete.cadro.ui.project
import digital.kete.cadro.ui.short
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What was picked, in the order of the choice. */
data class Picked(val takes: List<Take> = emptyList(), val reading: Boolean = false, val unread: Int = 0, val pictureSeconds: Int = 2) {
    fun ready(): List<Take> = takes.map { if (it.kind == TakeKind.PICTURE) it.copy(keptMs = pictureSeconds * SECOND) else it }
    val lengthMs get() = ready().sumOf { it.keptMs }
}

class AddMediaModel(private val tools: Tools) : ViewModel() {
    private val _state = MutableStateFlow(Picked())
    val state: StateFlow<Picked> = _state

    fun read(uris: List<Uri>) = viewModelScope.launch {
        _state.value = Picked(reading = true, pictureSeconds = _state.value.pictureSeconds)
        uris.forEach { uri ->
            val take = tools.importer.take(uri, _state.value.pictureSeconds * SECOND)
            _state.update { if (take == null) it.copy(unread = it.unread + 1) else it.copy(takes = it.takes + take) }
        }
        _state.update { it.copy(reading = false) }
    }

    fun swap(a: Int, b: Int) = _state.update { it.copy(takes = it.takes.toMutableList().apply { val kept = this[a]; this[a] = this[b]; this[b] = kept }) }

    fun time(seconds: Int) = _state.update { it.copy(pictureSeconds = seconds) }
}

/** Recent phones show 1, 2, 3 on the choices and give them back in that order; older ones choose the order themselves. */
private val visual = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo, isOrderedSelection = true)

/** Several pictures and videos at once, each becoming a section. The phone's own picker is used: no access to the gallery is asked. */
@Composable
fun AddMedia(id: String, onBack: () -> Unit) {
    val tools = LocalTools.current
    val model = viewModel { AddMediaModel(tools) }
    val state by model.state.collectAsStateWithLifecycle()
    val project = project(id).value
    var asked by rememberSaveable { mutableStateOf(false) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MOST)) { uris -> if (uris.isNotEmpty()) model.read(uris) else if (model.state.value.takes.isEmpty()) onBack() }
    LaunchedEffect(Unit) { if (!asked) { asked = true; pick.launch(visual) } }
    val resources = LocalContext.current.resources
    val empty = project?.sections.orEmpty().count { it.take == null }
    var fill by rememberSaveable { mutableStateOf(true) }
    var held by rememberSaveable { mutableStateOf<Int?>(null) }
    // Where each file goes, exactly as it will be added.
    val edits = project?.spread(state.ready(), fill) { resources.getString(R.string.section_n, it) }.orEmpty()
    val places = edits.map { edit -> when (edit) { is Edit.AddTake -> project!!.section(edit.id)!!.name; is Edit.AddSection -> edit.section.name; else -> "" } }
    Page {
        TopLine(stringResource(R.string.media_title), onBack, stringResource(R.string.back))
        Box(Modifier.weight(1f).padding(horizontal = 20.dp)) {
            if (state.reading && state.takes.isEmpty()) Quiet(stringResource(R.string.media_reading), Modifier.align(Alignment.Center))
            else if (state.takes.isEmpty()) Column(Modifier.align(Alignment.Center), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
                Quiet(if (state.unread > 0) unread(state.unread) else stringResource(R.string.media_none))
                Action(stringResource(R.string.media_pick), { pick.launch(visual) }, icon = Icon.Photo)
            } else LazyVerticalGrid(GridCells.Adaptive(96.dp), Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(state.ready(), { _, take -> take.id }) { i, take ->
                    Column(Modifier.clip(Medium).selectable(held == i, role = Role.Button) { val first = held; if (first == null) held = i else { model.swap(first, i); held = null } }) { Box(Modifier.aspectRatio(3 / 4f).clip(Medium).then(if (held == i) Modifier.border(3.dp, palette.accent, Medium) else Modifier)) {
                        Picture(thumbOf(take.file), Modifier.fillMaxSize())
                        Tag("${i + 1}", modifier = Modifier.align(Alignment.TopStart).padding(6.dp))
                        Tag(short(take.keptMs), icon = if (take.kind == TakeKind.PICTURE) Icon.Photo else Icon.Camera, modifier = Modifier.align(Alignment.BottomStart).padding(6.dp))
                    }
                    Text(places.getOrElse(i) { "" }, Modifier.padding(vertical = 5.dp), style = Type.label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                }
            }
        }
        if (state.takes.isNotEmpty()) Foot {
            if (state.unread > 0) Quiet(unread(state.unread))
            if (state.takes.size > 1) Quiet(stringResource(R.string.media_swap))
            if (empty > 0) stringResource(R.string.media_fill).let { label -> Item(label, detail = pluralStringResource(R.plurals.media_fill_text, empty, empty), trail = { Toggle(fill, label, { fill = it }) }) }
            if (state.takes.any { it.kind == TakeKind.PICTURE }) {
                Text(stringResource(R.string.media_time), style = Type.strong)
                Chips(listOf(1, 2, 3, 5).map { it to short(it * SECOND) }, state.pictureSeconds, model::time, mono = true)
            }
            Action(
                if (state.reading) stringResource(R.string.media_reading) else stringResource(R.string.media_add_time, long(state.lengthMs)),
                {
                    tools.scope.launch { tools.store.edit(id, *edits.toTypedArray()); onBack() }
                },
                Modifier.fillMaxWidth(), Look.PRIMARY, enabled = !state.reading,
            )
        }
    }
}

@Composable
private fun unread(count: Int) = pluralStringResource(R.plurals.media_unread, count, count)

/** One file for one section. It keeps the planned time when it can, then is adjusted. */
@Composable
fun FillSection(id: String, sectionId: String, onBack: () -> Unit, onFilled: () -> Unit) {
    val tools = LocalTools.current
    var asked by rememberSaveable { mutableStateOf(false) }
    var unread by rememberSaveable { mutableStateOf(false) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) onBack() else tools.scope.launch {
            val planned = tools.store.get(id)?.section(sectionId)?.plannedMs ?: return@launch
            val take = tools.importer.take(uri, planned)
            if (take == null) unread = true else {
                tools.store.edit(id, Edit.AddTake(sectionId, if (take.kind == TakeKind.PICTURE) take else take.copy(keptMs = minOf(planned, take.lengthMs))))
                onFilled()
            }
        }
    }
    LaunchedEffect(Unit) { if (!asked) { asked = true; pick.launch(visual) } }
    Page {
        TopLine("", onBack, stringResource(R.string.back))
        Column(Modifier.weight(1f).fillMaxWidth(), Arrangement.spacedBy(12.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
            Quiet(if (unread) unread(1) else stringResource(R.string.media_reading))
            if (unread) Action(stringResource(R.string.media_pick), { unread = false; pick.launch(visual) }, icon = Icon.Photo)
        }
    }
}

private const val MOST = 30
