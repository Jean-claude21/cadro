package digital.kete.cadro.vision

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.os.Build
import android.util.Log
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import digital.kete.cadro.domain.Take
import digital.kete.cadro.domain.filming.looksAway
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** Looks at finished takes, on the phone: the models are inside the app and nothing is sent. */
class Vision {
    /** Whether the person mostly looked away from the camera. Null when there is nobody, or no certainty. */
    suspend fun away(take: Take): Boolean? = withContext(Dispatchers.Default) {
        val detector = FaceDetection.getClient(FaceDetectorOptions.Builder().setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE).setMinFaceSize(.06f).build())
        val video = MediaMetadataRetriever()
        try {
            video.setDataSource(take.file)
            val turns = (1..LOOKS).mapNotNull { n ->
                ensureActive()
                val picture = video.at(take.startMs + take.keptMs * n / (LOOKS + 1)) ?: return@mapNotNull null
                Tasks.await(detector.process(InputImage.fromBitmap(picture, 0))).maxByOrNull { it.boundingBox.width() }?.let { it.headEulerAngleY to it.headEulerAngleX }
            }
            looksAway(turns, LOOKS)
        } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { Log.w("CadroVision", "nothing seen in ${take.id}", e); null } finally { video.release(); detector.close() }
    }

    private fun MediaMetadataRetriever.at(ms: Long): Bitmap? =
        if (Build.VERSION.SDK_INT >= 27) getScaledFrameAtTime(ms * 1_000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 720, 1280) else getFrameAtTime(ms * 1_000)

    private companion object { const val LOOKS = 6 }
}
