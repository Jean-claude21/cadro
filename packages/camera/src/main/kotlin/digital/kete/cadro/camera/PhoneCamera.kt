package digital.kete.cadro.camera

import android.annotation.SuppressLint
import android.content.Context
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.TotalCaptureResult
import android.os.SystemClock
import android.util.Log
import android.util.Range
import android.view.Surface
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.core.SurfaceRequest
import androidx.camera.core.UseCase
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import digital.kete.cadro.domain.filming.Face
import digital.kete.cadro.domain.filming.Footage
import digital.kete.cadro.domain.filming.Shooter
import digital.kete.cadro.domain.filming.Shooting
import digital.kete.cadro.domain.filming.Sight
import digital.kete.cadro.domain.filming.lux
import digital.kete.cadro.domain.filming.upright
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull

/** The phone's camera through CameraX: a preview, and one recording at a time in full HD when possible. */
class PhoneCamera(private val context: Context, private val newFile: () -> File) : Shooter {
    private val _preview = MutableStateFlow<SurfaceRequest?>(null)
    internal val preview: StateFlow<SurfaceRequest?> = _preview
    private val video = MutableStateFlow<VideoCapture<Recorder>?>(null)
    private var provider: ProcessCameraProvider? = null
    private var bound = emptyArray<UseCase>()
    /** The nearest face and the light, as the camera measures them with each picture. No second stream is needed. */
    private val _seen = MutableStateFlow(Sight())
    val seen: StateFlow<Sight> = _seen

    /** Without the microphone, videos have no sound but filming works. */
    var withSound = true
    var front = false
        private set
    var canFlip = false
        private set

    /** How the screen is turned, as [Surface] counts it. The next recording stands the way the screen does. */
    var turned = Surface.ROTATION_0
        set(value) {
            field = value
            bound.forEach { if (it is Preview) it.targetRotation = value else if (it is VideoCapture<*>) it.targetRotation = value }
        }

    /** Starts the picture. Returns false when no camera answers. */
    suspend fun open(owner: LifecycleOwner, front: Boolean = this.front): Boolean = try {
        val cameras = ProcessCameraProvider.awaitInstance(context).also { provider = it }
        val back = cameras.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)
        val self = cameras.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)
        canFlip = back && self
        this.front = if (front) self else !back
        val recorder = Recorder.Builder()
            .setQualitySelector(QualitySelector.fromOrderedList(listOf(Quality.FHD, Quality.HD, Quality.SD), FallbackStrategy.lowerQualityOrHigherThan(Quality.SD)))
            .build()
        val capture = VideoCapture.Builder(recorder).setTargetRotation(turned).setTargetFrameRate(Range(30, 30)).build()
        val selector = if (this.front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
        _seen.value = Sight()
        val preview = Preview.Builder().setTargetRotation(turned).also { watch(it, cameras, selector) }.build().apply { setSurfaceProvider { _preview.value = it } }
        cameras.unbindAll()
        cameras.bindToLifecycle(owner, selector, preview, capture)
        bound = arrayOf(preview, capture)
        video.value = capture
        true
    } catch (e: Exception) {
        Log.e(TAG, "camera not available", e)
        video.value = null
        false
    }

    @OptIn(ExperimentalCamera2Interop::class)
    private fun watch(preview: Preview.Builder, cameras: ProcessCameraProvider, selector: CameraSelector) = try {
        val camera = Camera2CameraInfo.from(cameras.getCameraInfo(selector))
        val faces = camera.getCameraCharacteristic(CameraCharacteristics.STATISTICS_INFO_AVAILABLE_FACE_DETECT_MODES)?.contains(CameraMetadata.STATISTICS_FACE_DETECT_MODE_SIMPLE) == true
        val sensor = camera.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE)
        val rotation = camera.getCameraCharacteristic(CameraCharacteristics.SENSOR_ORIENTATION) ?: 90
        val opening = camera.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_AVAILABLE_APERTURES)?.firstOrNull()
        Log.i(TAG, "faces $faces, sensor $sensor, rotation $rotation")
        val extender = Camera2Interop.Extender(preview)
        if (faces) extender.setCaptureRequestOption(CaptureRequest.STATISTICS_FACE_DETECT_MODE, CameraMetadata.STATISTICS_FACE_DETECT_MODE_SIMPLE)
        extender.setSessionCaptureCallback(object : CameraCaptureSession.CaptureCallback() {
            override fun onCaptureCompleted(session: CameraCaptureSession, request: CaptureRequest, result: TotalCaptureResult) {
                if (result.frameNumber % 6 != 0L) return
                _seen.value = Sight(face = if (faces && sensor != null) faceIn(result, sensor.width(), sensor.height(), rotation) else null, lux = lightOf(result, opening))
            }
        })
    } catch (e: Exception) { Log.w(TAG, "this camera says nothing about its pictures", e) }

    private fun faceIn(result: CaptureResult, width: Int, height: Int, rotation: Int): Face? {
        val nearest = result.get(CaptureResult.STATISTICS_FACES)?.filter { it.score >= 30 }?.maxByOrNull { it.bounds.width() * it.bounds.height() }?.bounds ?: return null
        val used = result.get(CaptureResult.SCALER_CROP_REGION)
        val x = used?.left ?: 0
        val y = used?.top ?: 0
        return upright(
            (nearest.left - x).toFloat(), (nearest.top - y).toFloat(), (nearest.right - x).toFloat(), (nearest.bottom - y).toFloat(),
            (used?.width() ?: width).toFloat(), (used?.height() ?: height).toFloat(), if (front) (rotation + turned * 90) % 360 else (rotation - turned * 90 + 360) % 360,
        )
    }

    private fun lightOf(result: CaptureResult, opening: Float?): Float? {
        val exposure = result.get(CaptureResult.SENSOR_EXPOSURE_TIME)?.takeIf { it > 0 } ?: return null
        val boost = result.get(CaptureResult.CONTROL_POST_RAW_SENSITIVITY_BOOST) ?: 100
        val iso = result.get(CaptureResult.SENSOR_SENSITIVITY)?.takeIf { it > 0 } ?: return null
        val aperture = (result.get(CaptureResult.LENS_APERTURE) ?: opening)?.takeIf { it > 0 } ?: return null
        return lux(exposure / 1e9, iso * boost / 100, aperture)
    }

    /** Lets go of what this screen opened, and nothing else: the next screen may already be filming. */
    fun close() {
        _seen.value = Sight()
        provider?.unbind(*bound)
        bound = emptyArray()
        video.value = null
        _preview.value = null
    }

    @SuppressLint("MissingPermission")
    override suspend fun start(): Shooting {
        // An order given while the camera opens is kept, not lost.
        val capture = withTimeout(8_000) { video.filterNotNull().first() }
        val file = newFile()
        val take = CurrentShooting(file)
        val pending = capture.output.prepareRecording(context, FileOutputOptions.Builder(file).build())
        take.recording = (if (withSound) pending.withAudioEnabled() else pending).start(ContextCompat.getMainExecutor(context), take::hear)
        // A slow microphone delays the first picture: better late than given up.
        try { withTimeout(8_000) { take.started.await() } } catch (e: Exception) { take.drop(); throw e }
        return take
    }

    private companion object {
        const val TAG = "CadroCamera"
        /** Some recorders never say that they have ended: nobody waits for ever. */
        const val PATIENCE = 8_000L
    }

    private class CurrentShooting(private val file: File) : Shooting {
        lateinit var recording: Recording
        val started = CompletableDeferred<Unit>()
        private val ended = CompletableDeferred<Footage?>()
        /** Phone time when the first picture was written, corrected by what the recorder says it wrote. */
        private var zero = 0L
        private var sound = false

        fun hear(event: VideoRecordEvent) {
            val written = event.recordingStats.recordedDurationNanos / 1_000_000
            sound = sound || event.recordingStats.audioStats.hasAudio()
            if (event is VideoRecordEvent.Status && written > 0) {
                val now = SystemClock.elapsedRealtime() - written
                if (zero == 0L || now < zero) zero = now
                started.complete(Unit)
            }
            if (event is VideoRecordEvent.Finalize) {
                if (event.hasError()) Log.w(TAG, "recording ended with ${event.error}", event.cause)
                // Some errors still leave a valid file: what counts is what was written.
                val usable = written > 0 && file.length() > 0 && event.error != VideoRecordEvent.Finalize.ERROR_NO_VALID_DATA && event.error != VideoRecordEvent.Finalize.ERROR_ENCODING_FAILED
                ended.complete(if (usable) Footage(file.path, written, sound) else null)
                started.completeExceptionally(IllegalStateException("recording ended before it started"))
            }
        }

        override fun positionMs() = if (zero == 0L) 0 else SystemClock.elapsedRealtime() - zero
        override suspend fun stop(): Footage? { recording.stop(); return withTimeoutOrNull(PATIENCE) { ended.await() } }
        override suspend fun drop() { recording.stop(); withTimeoutOrNull(PATIENCE) { ended.await() }; file.delete() }
    }
}
