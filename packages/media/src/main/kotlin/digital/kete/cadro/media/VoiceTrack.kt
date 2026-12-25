package digital.kete.cadro.media

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import java.io.File

/** Records the person telling the video. */
class VoiceTrack(context: Context, val file: File) {
    @Suppress("DEPRECATION")
    private val recorder = (if (Build.VERSION.SDK_INT >= 31) MediaRecorder(context) else MediaRecorder()).apply {
        setAudioSource(MediaRecorder.AudioSource.MIC)
        setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
        setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
        setAudioChannels(1)
        setAudioSamplingRate(48_000)
        setAudioEncodingBitRate(128_000)
        setOutputFile(file.path)
    }

    fun start() { recorder.prepare(); recorder.start() }
    fun pause() = recorder.pause()
    fun resume() = recorder.resume()

    /** Returns false when nothing was recorded. */
    fun stop(): Boolean = try { recorder.stop(); file.length() > 0 } catch (_: RuntimeException) { file.delete(); false } finally { recorder.release() }
}
