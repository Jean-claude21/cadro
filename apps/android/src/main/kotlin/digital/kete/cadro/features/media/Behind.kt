package digital.kete.cadro.features.media

import android.net.Uri
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import digital.kete.cadro.R
import digital.kete.cadro.design.Action
import digital.kete.cadro.design.Figure
import digital.kete.cadro.design.Foot
import digital.kete.cadro.design.Frame
import digital.kete.cadro.design.Icon
import digital.kete.cadro.design.Line
import digital.kete.cadro.design.Look
import digital.kete.cadro.design.Pick
import digital.kete.cadro.design.Quiet
import digital.kete.cadro.design.Tag
import digital.kete.cadro.design.TopLine
import digital.kete.cadro.design.Type
import digital.kete.cadro.design.thumbOf
import digital.kete.cadro.domain.Backdrop
import digital.kete.cadro.domain.Edit
import digital.kete.cadro.domain.Scene
import digital.kete.cadro.domain.TakeKind
import digital.kete.cadro.media.Outline
import digital.kete.cadro.media.Thumbs
import digital.kete.cadro.ui.LocalTools
import digital.kete.cadro.ui.Page
import digital.kete.cadro.ui.edit
import digital.kete.cadro.ui.project
import digital.kete.cadro.vision.Outlines
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@Composable
internal fun behindName(backdrop: Backdrop?): String = stringResource(when (backdrop) {
    null -> R.string.behind_none
    Backdrop.BLUR -> R.string.behind_blur
    Backdrop.WHITE -> R.string.behind_white
    Backdrop.BLACK -> R.string.behind_black
    Backdrop.TINT -> R.string.behind_tint
    Backdrop.PICTURE -> R.string.behind_picture
})

private enum class Trouble { NOBODY, SPACE, FAILED }

/** Changes what is behind the person, once, in a new file. The take that was filmed stays. */
@Composable
fun Behind(id: String, sectionId: String, onBack: () -> Unit) {
    val tools = LocalTools.current
    val scope = rememberCoroutineScope()
    val project = project(id).value ?: return
    val section = project.section(sectionId)
    val take = section?.take
    if (section == null || take == null || take.kind == TakeKind.PICTURE) return LaunchedEffect(Unit) { onBack() }
    var work by remember { mutableStateOf<Job?>(null) }
    var percent by remember { mutableIntStateOf(0) }
    var trouble by rememberSaveable { mutableStateOf<Trouble?>(null) }

    fun change(to: Backdrop, place: Uri? = null) {
        if (work != null) return
        trouble = null
        percent = 0
        work = scope.launch {
            var made: File? = null
            var kept = false
            var picture: File? = null
            try {
                if (tools.media.free() < take.lengthMs * 1_500 + 60_000_000) { trouble = Trouble.SPACE; return@launch }
                if (!Outlines.somebodyIn(take)) { trouble = Trouble.NOBODY; return@launch }
                picture = place?.let { tools.importer.place(it) ?: error("the picture cannot be read") }
                val file = tools.media.create("mp4").also { made = it }
                Outlines().use { outlines ->
                    tools.exporter.behind(take, to, project.dress.tint, picture, { seen -> outlines.of(seen) { w, h, bytes -> Outline(w, h, bytes) } }, file) { percent = it }
                }
                Thumbs.write(take.copy(file = file.path))
                tools.store.edit(id, Edit.SetScene(sectionId, take.id, Scene(file.path, to)))
                kept = true
            } catch (e: CancellationException) { throw e } catch (e: Exception) {
                Log.e("Cadro", "the place behind cannot be changed", e)
                trouble = Trouble.FAILED
            } finally {
                picture?.delete()
                if (!kept) made?.delete()
                work = null
            }
        }
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? -> if (uri != null) change(Backdrop.PICTURE, uri) }
    val view = LocalView.current
    val busy = work != null
    DisposableEffect(busy) { view.keepScreenOn = busy; onDispose { view.keepScreenOn = false } }
    Page {
        TopLine(stringResource(R.string.behind), onBack, stringResource(R.string.back))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 16.dp)) {
            Preview(project, section, take, 300, Modifier.align(Alignment.CenterHorizontally)) { height -> Frame(thumbOf(take.shownFile), height.dp, format = project.format) }
            Quiet(stringResource(R.string.behind_text), Modifier.padding(top = 10.dp, bottom = 6.dp))
            trouble?.let { Tag(stringResource(when (it) { Trouble.NOBODY -> R.string.behind_nobody; Trouble.SPACE -> R.string.export_failed_space; Trouble.FAILED -> R.string.behind_failed }), warn = true, icon = Icon.Alert, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
            if (!busy) {
                val now = take.scene?.backdrop
                Pick(now == null, stringResource(R.string.behind_none), stringResource(R.string.behind_none_text)) { trouble = null; tools.edit(id, Edit.SetScene(sectionId, take.id, null)) }
                Backdrop.entries.filter { it != Backdrop.TINT || project.dress.tint != null }.forEach { each ->
                    Line()
                    Pick(now == each, behindName(each)) { if (each == Backdrop.PICTURE) pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) else if (now != each) change(each) }
                }
            }
        }
        if (busy) Foot {
            Text(stringResource(R.string.behind_working), style = Type.strong)
            Figure(stringResource(R.string.percent, percent), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            Action(stringResource(R.string.cancel), { work?.cancel() }, Modifier.fillMaxWidth(), Look.GHOST)
        }
    }
}
