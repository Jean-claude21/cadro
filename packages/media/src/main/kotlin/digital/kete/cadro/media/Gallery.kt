package digital.kete.cadro.media

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/** Puts a finished video where the phone keeps its videos. */
class Gallery(private val context: Context) {
    /** Old phones need the person's permission to write there. */
    val needsPermission get() = Build.VERSION.SDK_INT < 29

    suspend fun save(video: File, name: String): Uri = withContext(Dispatchers.IO) {
        val title = clean(name)
        if (needsPermission) old(video, title) else recent(video, title)
    }

    /** A picture, next to the videos. */
    suspend fun save(picture: Bitmap, name: String): Uri = withContext(Dispatchers.IO) {
        val draft = File(context.cacheDir, "cover.jpg")
        try {
            draft.outputStream().use { picture.compress(Bitmap.CompressFormat.JPEG, 94, it) }
            val title = clean(name)
            if (needsPermission) old(draft, title, picture = true) else recent(draft, title, picture = true)
        } finally { draft.delete() }
    }

    private fun clean(name: String) = name.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), " ").trim().take(80).ifEmpty { "Cadro" }

    private fun recent(file: File, title: String, picture: Boolean = false): Uri {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, if (picture) "$title.jpg" else "$title.mp4")
            put(MediaStore.Video.Media.MIME_TYPE, if (picture) "image/jpeg" else "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, "${if (picture) Environment.DIRECTORY_PICTURES else Environment.DIRECTORY_MOVIES}/Cadro")
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }
        val shelf = MediaStore.VOLUME_EXTERNAL_PRIMARY.let { if (picture) MediaStore.Images.Media.getContentUri(it) else MediaStore.Video.Media.getContentUri(it) }
        val uri = resolver.insert(shelf, values)!!
        try {
            resolver.openOutputStream(uri)!!.use { out -> file.inputStream().use { it.copyTo(out) } }
            resolver.update(uri, ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }, null, null)
        } catch (e: Exception) { resolver.delete(uri, null, null); throw e }
        return uri
    }

    @Suppress("DEPRECATION")
    private suspend fun old(file: File, title: String, picture: Boolean = false): Uri {
        val folder = File(Environment.getExternalStoragePublicDirectory(if (picture) Environment.DIRECTORY_PICTURES else Environment.DIRECTORY_MOVIES), "Cadro").apply { mkdirs() }
        val end = if (picture) "jpg" else "mp4"
        val target = generateSequence(0) { it + 1 }.map { File(folder, if (it == 0) "$title.$end" else "$title ($it).$end") }.first { !it.exists() }
        file.copyTo(target)
        return suspendCancellableCoroutine { next -> MediaScannerConnection.scanFile(context, arrayOf(target.path), arrayOf(if (picture) "image/jpeg" else "video/mp4")) { _, uri -> next.resume(uri ?: Uri.fromFile(target)) } }
    }
}
