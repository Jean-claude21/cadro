package digital.kete.cadro.media

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume

/** Puts a finished video where the phone keeps its videos. */
class Gallery(private val context: Context) {
    /** Old phones need the person's permission to write there. */
    val needsPermission get() = Build.VERSION.SDK_INT < 29

    suspend fun save(video: File, name: String): Uri = withContext(Dispatchers.IO) {
        val title = name.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), " ").trim().take(80).ifEmpty { "Cadro" }
        if (needsPermission) old(video, title) else recent(video, title)
    }

    private fun recent(video: File, title: String): Uri {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, "$title.mp4")
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/Cadro")
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), values)!!
        try {
            resolver.openOutputStream(uri)!!.use { out -> video.inputStream().use { it.copyTo(out) } }
            resolver.update(uri, ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }, null, null)
        } catch (e: Exception) { resolver.delete(uri, null, null); throw e }
        return uri
    }

    @Suppress("DEPRECATION")
    private suspend fun old(video: File, title: String): Uri {
        val folder = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES), "Cadro").apply { mkdirs() }
        val target = generateSequence(0) { it + 1 }.map { File(folder, if (it == 0) "$title.mp4" else "$title ($it).mp4") }.first { !it.exists() }
        video.copyTo(target)
        return suspendCancellableCoroutine { next -> MediaScannerConnection.scanFile(context, arrayOf(target.path), arrayOf("video/mp4")) { _, uri -> next.resume(uri ?: Uri.fromFile(target)) } }
    }
}
