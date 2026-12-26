package digital.kete.cadro.vision

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.util.Log
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.Segmentation
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions
import digital.kete.cadro.domain.Take
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.nio.ByteBuffer

/** Finds the shape of the person in each picture of a video, on the phone. Close it when the video is done. */
class Outlines(video: Boolean = true) : Closeable {
    private val segmenter = Segmentation.getClient(SelfieSegmenterOptions.Builder().setDetectorMode(if (video) SelfieSegmenterOptions.STREAM_MODE else SelfieSegmenterOptions.SINGLE_IMAGE_MODE).build())
    private var bytes = ByteBuffer.allocateDirect(0)

    /** One byte per point, 0 behind and 255 for the person, with the width and the height. */
    fun <T> of(picture: Bitmap, use: (Int, Int, ByteBuffer) -> T): T {
        val mask = Tasks.await(segmenter.process(InputImage.fromBitmap(picture, 0)))
        val size = mask.width * mask.height
        if (bytes.capacity() < size) bytes = ByteBuffer.allocateDirect(size)
        bytes.clear()
        val sure = mask.buffer.apply { rewind() }.asFloatBuffer()
        repeat(size) { bytes.put((sure.get() * 255).toInt().coerceIn(0, 255).toByte()) }
        bytes.rewind()
        return use(mask.width, mask.height, bytes)
    }

    override fun close() = segmenter.close()

    companion object {
        /** Whether somebody can be told from the place behind, before making a whole new video. */
        suspend fun somebodyIn(take: Take): Boolean = withContext(Dispatchers.Default) {
            val video = MediaMetadataRetriever()
            try {
                video.setDataSource(take.file)
                Outlines(video = false).use { outlines ->
                    (1..3).count { n ->
                        val picture = video.getFrameAtTime((take.startMs + take.keptMs * n / 4) * 1_000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC) ?: return@count false
                        outlines.of(picture) { w, h, bytes -> val points = w * h; (0 until points).count { bytes.get(it).toInt() and 0xFF > 178 } > points * SMALLEST }
                    } >= 2
                }
            } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { Log.w("CadroVision", "no outline in ${take.id}", e); false } finally { video.release() }
        }

        private const val SMALLEST = .04
    }
}
