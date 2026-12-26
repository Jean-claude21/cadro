package digital.kete.cadro.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.util.Log
import androidx.exifinterface.media.ExifInterface
import digital.kete.cadro.domain.MAX_SECTION_MS
import digital.kete.cadro.domain.SECOND
import digital.kete.cadro.domain.Sound
import digital.kete.cadro.domain.SoundRole
import digital.kete.cadro.domain.Take
import digital.kete.cadro.domain.TakeKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max

/** Copies what the person chose into the app: the original can then move or disappear without harm. */
class Importer(private val context: Context, private val newFile: (String) -> File) {
    /** Null when the file cannot be read as a picture or a video. */
    suspend fun take(uri: Uri, pictureMs: Long): Take? = withContext(Dispatchers.IO) {
        attempt(uri) { if (context.contentResolver.getType(uri)?.startsWith("video") == true) video(uri) else picture(uri, pictureMs) }
    }

    suspend fun music(uri: Uri): Sound? = withContext(Dispatchers.IO) {
        attempt(uri) {
            val file = copy(uri, "audio")
            val length = length(file, sound = true).first
            if (length <= 0) { file.delete(); null } else Sound(role = SoundRole.MUSIC, file = file.path, name = name(uri), lengthMs = length, volume = 40, lowerUnderVoice = true, fadeOut = true)
        }
    }

    /** A logo keeps what is transparent. */
    suspend fun logo(uri: Uri): String? = withContext(Dispatchers.IO) { attempt(uri) { plain(uri, 640, "png", Bitmap.CompressFormat.PNG) } }

    /** A picture to put behind somebody. */
    suspend fun place(uri: Uri): File? = withContext(Dispatchers.IO) { attempt(uri) { plain(uri, 1_920, "jpg", Bitmap.CompressFormat.JPEG)?.let(::File) } }

    private fun plain(uri: Uri, side: Int, extension: String, format: Bitmap.CompressFormat): String? {
        val picture = decode(uri) ?: return null
        val scale = minOf(1f, side / max(picture.width, picture.height).toFloat())
        val file = newFile(extension)
        file.outputStream().use { Bitmap.createScaledBitmap(picture, (picture.width * scale).toInt().coerceAtLeast(1), (picture.height * scale).toInt().coerceAtLeast(1), true).compress(format, 92, it) }
        return file.path
    }

    private suspend fun <T> attempt(uri: Uri, how: suspend () -> T?): T? = try { how() } catch (e: Exception) { Log.w("CadroMedia", "cannot import $uri", e); null }

    private suspend fun video(uri: Uri): Take? {
        val file = copy(uri, "mp4")
        val (length, sound) = length(file, sound = false)
        if (length < SECOND / 2) { file.delete(); return null }
        return Take(kind = TakeKind.IMPORTED, file = file.path, lengthMs = length, keptMs = length.coerceAtMost(MAX_SECTION_MS), hasSound = sound).also { Thumbs.write(it) }
    }

    /** Pictures are turned the right way and kept at a size that fills the video, even zoomed. */
    private suspend fun picture(uri: Uri, ms: Long): Take? {
        val picture = decode(uri) ?: return null
        val file = newFile("jpg")
        file.outputStream().use { picture.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        return Take(kind = TakeKind.PICTURE, file = file.path, lengthMs = 0, keptMs = ms).also { Thumbs.write(it) }
    }

    private fun decode(uri: Uri): Bitmap? {
        if (Build.VERSION.SDK_INT >= 28) return ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val scale = LONG_SIDE / max(info.size.width, info.size.height).toFloat()
            if (scale < 1) decoder.setTargetSize((info.size.width * scale).toInt().coerceAtLeast(1), (info.size.height * scale).toInt().coerceAtLeast(1))
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / sample > LONG_SIDE) sample *= 2
        val raw = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) } ?: return null
        val turn = context.contentResolver.openInputStream(uri)?.use { ExifInterface(it).rotationDegrees } ?: 0
        return if (turn == 0) raw else Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, Matrix().apply { postRotate(turn.toFloat()) }, true)
    }

    private fun copy(uri: Uri, extension: String): File = newFile(extension).also { file ->
        try { context.contentResolver.openInputStream(uri)!!.use { from -> file.outputStream().use { from.copyTo(it) } } } catch (e: Exception) { file.delete(); throw e }
    }

    private fun length(file: File, sound: Boolean): Pair<Long, Boolean> = MediaMetadataRetriever().run {
        try {
            setDataSource(file.path)
            val hasSound = extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes"
            val hasVideo = extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO) == "yes"
            val length = extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0
            (if (if (sound) hasSound else hasVideo) length else 0L) to hasSound
        } catch (_: RuntimeException) { 0L to false } finally { release() }
    }

    private fun name(uri: Uri): String = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
    }.getOrNull().orEmpty()

    private companion object { const val LONG_SIDE = 2_560 }
}
