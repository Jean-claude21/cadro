package digital.kete.cadro.media

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.util.Log
import digital.kete.cadro.design.thumbOf
import digital.kete.cadro.domain.Take
import digital.kete.cadro.domain.TakeKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Writes the small picture that stands for a take, next to its file. */
object Thumbs {
    private const val SHORT_SIDE = 720

    suspend fun write(take: Take) = withContext(Dispatchers.IO) {
        try {
            val picture = if (take.kind == TakeKind.PICTURE) small(take.file) else frame(take.file, take.startMs + minOf(take.keptMs / 3, 700))
            if (picture != null) {
                // Written aside first: a reader never sees half a picture.
                val target = thumbOf(take.file)
                val draft = File("${target.path}.part")
                draft.outputStream().use { picture.compress(Bitmap.CompressFormat.JPEG, 85, it) }
                draft.renameTo(target)
            }
        } catch (e: Exception) { Log.w("CadroMedia", "no picture for ${take.file}", e) }
        Unit
    }

    /** The picture of a video at one moment, whole, in its own file: it can stand still in the montage. */
    suspend fun still(take: Take, atMs: Long, to: File): Boolean = withContext(Dispatchers.IO) {
        val picture = runCatching { frame(take.shownFile, atMs, 1_080) }.getOrNull() ?: return@withContext false
        to.outputStream().use { picture.compress(Bitmap.CompressFormat.JPEG, 95, it) }
    }

    private fun small(file: String): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file, bounds)
        var sample = 1
        while (minOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= SHORT_SIDE) sample *= 2
        return BitmapFactory.decodeFile(file, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    fun frame(file: String, atMs: Long, shortSide: Int = SHORT_SIDE): Bitmap? = MediaMetadataRetriever().run {
        try {
            setDataSource(file)
            val full = getFrameAtTime(atMs * 1_000, MediaMetadataRetriever.OPTION_CLOSEST) ?: getFrameAtTime(atMs * 1_000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC) ?: return null
            val scale = shortSide / minOf(full.width, full.height).toFloat()
            if (scale >= 1f) full else Bitmap.createScaledBitmap(full, (full.width * scale).toInt(), (full.height * scale).toInt(), true)
        } finally { release() }
    }
}
