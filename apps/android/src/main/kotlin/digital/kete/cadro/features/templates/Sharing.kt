package digital.kete.cadro.features.templates

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import android.widget.Toast
import androidx.core.content.FileProvider
import digital.kete.cadro.R
import digital.kete.cadro.domain.Template
import digital.kete.cadro.domain.TemplateFile
import digital.kete.cadro.link.Link
import digital.kete.cadro.link.Refusal
import digital.kete.cadro.link.Unlinked
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

const val TEMPLATE_TYPE = "application/vnd.cadro.template+json"

/** Writes a template where another app can read it. */
internal fun fileOf(context: Context, template: Template, name: String): Uri {
    val folder = File(context.cacheDir, "shared").apply { deleteRecursively(); mkdirs() }
    val file = File(folder, name.replace(Regex("""[^\p{L}\p{N} _-]"""), "").trim().take(40).ifEmpty { "template" } + ".cadro")
    file.writeText(TemplateFile.write(template))
    return FileProvider.getUriForFile(context, "${context.packageName}.files", file)
}

internal fun share(context: Context, template: Template, name: String) {
    val uri = fileOf(context, template, name)
    val send = Intent(Intent.ACTION_SEND).setType(TEMPLATE_TYPE).putExtra(Intent.EXTRA_STREAM, uri).putExtra(Intent.EXTRA_TEXT, context.getString(R.string.template_shared, name)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    send.clipData = ClipData.newRawUri(null, uri)
    context.startActivity(Intent.createChooser(send, null))
}

/** Puts the template behind an address, then lets the person choose who receives it. */
internal suspend fun shareLink(context: Context, link: Link, template: Template, name: String) {
    val address = try { link.share(template) } catch (e: IOException) {
        Log.i("Cadro", "no link", e)
        val text = when { e is Unlinked -> R.string.account_closed; e is Refusal && e.status == 409 -> R.string.template_link_many; else -> R.string.template_offline }
        return Toast.makeText(context, text, Toast.LENGTH_LONG).show()
    }
    context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, context.getString(R.string.template_link_shared, name, address)), null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

/** Null when the file is not a template: nothing was changed. */
suspend fun templateIn(context: Context, uri: Uri): Template? = withContext(Dispatchers.IO) {
    runCatching {
        context.contentResolver.openInputStream(uri)!!.use { stream ->
            // Never reads a huge file to its end.
            val bytes = ByteArray(TemplateFile.MOST_BYTES + 1)
            var size = 0
            while (size < bytes.size) { val read = stream.read(bytes, size, bytes.size - size); if (read < 0) break; size += read }
            if (size > TemplateFile.MOST_BYTES) null else TemplateFile.read(String(bytes, 0, size))
        }
    }.getOrNull()
}
