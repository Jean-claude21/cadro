package digital.kete.cadro.camera

import android.annotation.SuppressLint
import android.content.Context
import android.os.SystemClock
import android.util.Log
import android.util.Range
import android.view.Surface
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.core.SurfaceRequest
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
import digital.kete.cadro.domain.filming.Footage
import digital.kete.cadro.domain.filming.Shooter
import digital.kete.cadro.domain.filming.Shooting
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeout
import java.io.File

/** The phone's camera through CameraX: a preview, and one recording at a time in vertical full HD when possible. */
class PhoneCamera(private val context: Context, private val newFile: () -> File) : Shooter {
    private val _preview = MutableStateFlow<SurfaceRequest?>(null)
    internal val preview: StateFlow<SurfaceRequest?> = _preview
    private val video = MutableStateFlow<VideoCapture<Recorder>?>(null)
    private var provider: ProcessCameraProvider? = null

    /** Without the microphone, videos have no sound but filming works. */
    var withSound = true
    var front = false
        private set
    var canFlip = false
        private set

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
        val capture = VideoCapture.Builder(recorder).setTargetRotation(Surface.ROTATION_0).setTargetFrameRate(Range(30, 30)).build()
        val preview = Preview.Builder().setTargetRotation(Surface.ROTATION_0).build().apply { setSurfaceProvider { _preview.value = it } }
        cameras.unbindAll()
        cameras.bindToLifecycle(owner, if (this.front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA, preview, capture)
        video.value = capture
        true
    } catch (e: Exception) {
        Log.e(TAG, "camera not available", e)
        video.value = null
        false
    }

    fun close() {
        provider?.unbindAll()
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
        try { withTimeout(4_000) { take.started.await() } } catch (e: Exception) { take.drop(); throw e }
        return take
    }

    private companion object { const val TAG = "CadroCamera" }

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
        override suspend fun stop(): Footage? { recording.stop(); return ended.await() }
        override suspend fun drop() { recording.stop(); ended.await(); file.delete() }
    }
}
