package digital.kete.cadro.features.finish

import android.Manifest
import android.graphics.Bitmap
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import digital.kete.cadro.R
import digital.kete.cadro.design.Action
import digital.kete.cadro.design.Band
import digital.kete.cadro.design.Choice
import digital.kete.cadro.design.Field
import digital.kete.cadro.design.Foot
import digital.kete.cadro.design.Icon
import digital.kete.cadro.design.Look
import digital.kete.cadro.design.Medium
import digital.kete.cadro.design.PartPicker
import digital.kete.cadro.design.Quiet
import digital.kete.cadro.design.TopLine
import digital.kete.cadro.design.framed
import digital.kete.cadro.design.palette
import digital.kete.cadro.domain.Cover
import digital.kete.cadro.domain.Edit
import digital.kete.cadro.domain.TextPosition
import digital.kete.cadro.domain.version
import digital.kete.cadro.media.Covers
import digital.kete.cadro.ui.LocalTools
import digital.kete.cadro.ui.Page
import digital.kete.cadro.ui.edit
import digital.kete.cadro.ui.long
import digital.kete.cadro.ui.project
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private enum class Saved { NO, BUSY, YES, FAILED }

/** The picture shown where the video is published: a moment of the video, with a title or not. */
@Composable
fun CoverPage(id: String, onBack: () -> Unit) {
    val tools = LocalTools.current
    val covers = LocalContext.current.let { remember { Covers(it) } }
    val whole = project(id).value ?: return
    val project = remember(whole) { whole.version() }
    if (project.filled.isEmpty()) return LaunchedEffect(Unit) { onBack() }
    val total = project.filledMs
    val kept = project.cover ?: Cover()
    var moment by rememberSaveable { mutableLongStateOf(kept.atMs.coerceIn(0, total)) }
    val cover = kept.copy(atMs = moment.coerceIn(0, total))
    var seen by remember { mutableStateOf<Bitmap?>(null) }
    var saved by rememberSaveable { mutableStateOf(Saved.NO) }
    // The picture before stays until the next one is ready.
    LaunchedEffect(project, cover) { covers.draw(project, cover, 540)?.let { seen = it } }
    fun change(next: Cover) { saved = Saved.NO; tools.edit(id, Edit.SetCover(next)) }
    fun save() {
        saved = Saved.BUSY
        tools.scope.launch {
            saved = try {
                val picture = covers.draw(project, cover)
                if (picture == null) Saved.FAILED else { tools.gallery.save(picture, project.title); Saved.YES }
            } catch (e: CancellationException) { throw e } catch (e: Exception) { Log.w("Cadro", "the cover was not saved", e); Saved.FAILED }
        }
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) save() else saved = Saved.FAILED }
    val label = stringResource(R.string.cover_moment)
    Page(Modifier.imePadding()) {
        TopLine(stringResource(R.string.cover), onBack, stringResource(R.string.back))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 16.dp)) {
            Box(Modifier.align(Alignment.CenterHorizontally).framed(project.format, 360.dp).clip(Medium).background(palette.soft)) {
                seen?.let { Image(it.asImageBitmap(), stringResource(R.string.cover), Modifier.fillMaxSize()) }
            }
            PartPicker(total, cover.atMs, 0, { moment = it }, { change(cover) }, label, long(cover.atMs), Modifier.padding(top = 14.dp)) { Band(project.filled, Modifier.fillMaxSize(), 64.dp) }
            Quiet(label, Modifier.padding(top = 6.dp, bottom = 12.dp))
            Field(cover.text, { change(cover.copy(text = it)) }, stringResource(R.string.cover_title), maxLength = 80, lines = 2)
            if (cover.text.isNotBlank()) Choice(
                listOf(TextPosition.TOP to stringResource(R.string.text_top), TextPosition.BOTTOM to stringResource(R.string.text_bottom)), cover.position, { change(cover.copy(position = it)) }, Modifier.padding(top = 12.dp),
            )
        }
        Foot {
            if (saved == Saved.YES || saved == Saved.FAILED) Quiet(stringResource(if (saved == Saved.YES) R.string.cover_saved else R.string.cover_failed), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            Action(stringResource(R.string.cover_save), { if (tools.gallery.needsPermission) ask.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE) else save() }, Modifier.fillMaxWidth(), Look.PRIMARY, Icon.Photo, enabled = seen != null && saved != Saved.BUSY)
        }
    }
}
