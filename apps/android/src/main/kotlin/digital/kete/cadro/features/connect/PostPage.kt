package digital.kete.cadro.features.connect

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import digital.kete.cadro.R
import digital.kete.cadro.design.Action
import digital.kete.cadro.design.Field
import digital.kete.cadro.design.Icon
import digital.kete.cadro.design.Item
import digital.kete.cadro.design.Quiet
import digital.kete.cadro.design.TopLine
import digital.kete.cadro.domain.Edit
import digital.kete.cadro.domain.Post
import digital.kete.cadro.ui.LocalTools
import digital.kete.cadro.ui.Page
import digital.kete.cadro.ui.edit
import digital.kete.cadro.ui.project

/** The title and the description that go with a video, ready to be pasted where it is published. */
@Composable
fun PostPage(id: String, onBack: () -> Unit, onCover: () -> Unit) {
    val tools = LocalTools.current
    val context = LocalContext.current
    val project = project(id).value ?: return
    val post = project.post ?: Post()
    Page {
        TopLine(stringResource(R.string.post), onBack, stringResource(R.string.back))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp, 8.dp, 20.dp, 24.dp)) {
            Quiet(stringResource(R.string.post_text), Modifier.padding(bottom = 12.dp))
            Field(post.title, { tools.edit(id, Edit.SetPost(post.copy(title = it))) }, stringResource(R.string.post_title), maxLength = 200, lines = 2)
            Action(stringResource(R.string.post_copy_title), { context.copy(post.title) }, Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 18.dp), icon = Icon.Copy, enabled = post.title.isNotBlank())
            Field(post.description, { tools.edit(id, Edit.SetPost(post.copy(description = it))) }, stringResource(R.string.post_description), maxLength = 5_000, lines = 7)
            Action(stringResource(R.string.post_copy_description), { context.copy(post.description) }, Modifier.fillMaxWidth().padding(top = 8.dp), icon = Icon.Copy, enabled = post.description.isNotBlank())
            if (project.filled.isNotEmpty()) Item(stringResource(R.string.cover), Modifier.padding(top = 18.dp), detail = stringResource(R.string.cover_text), icon = Icon.Photo, onClick = onCover)
        }
    }
}

private fun Context.copy(text: String) {
    getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(null, text))
    // Since Android 13 the system says it itself.
    if (Build.VERSION.SDK_INT < 33) Toast.makeText(this, R.string.copied, Toast.LENGTH_SHORT).show()
}
