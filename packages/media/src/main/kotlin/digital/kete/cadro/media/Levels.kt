package digital.kete.cadro.media

import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.nio.ByteOrder
import kotlin.math.sqrt

/** How loud a sound file is, from 0 to 1, one value every [STEP_MS]. */
object Levels {
    const val STEP_MS = 50L

    suspend fun of(file: String, stepMs: Long = STEP_MS): List<Float> = withContext(Dispatchers.Default) {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        val levels = ArrayList<Float>()
        try {
            extractor.setDataSource(file)
            val track = (0 until extractor.trackCount).firstOrNull { extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)!!.startsWith("audio/") } ?: return@withContext levels
            extractor.selectTrack(track)
            val given = extractor.getTrackFormat(track)
            codec = MediaCodec.createDecoderByType(given.getString(MediaFormat.KEY_MIME)!!).apply { configure(given, null, null, 0); start() }
            var perStep = 0
            var float = false
            var sum = 0.0
            var count = 0
            fun format(f: MediaFormat) {
                perStep = (f.getInteger(MediaFormat.KEY_SAMPLE_RATE) * stepMs / 1_000).toInt() * f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                float = f.containsKey(MediaFormat.KEY_PCM_ENCODING) && f.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
            }
            format(given)
            val info = MediaCodec.BufferInfo()
            var fed = false
            while (true) {
                ensureActive()
                if (!fed) codec.dequeueInputBuffer(5_000).takeIf { it >= 0 }?.let { index ->
                    val size = extractor.readSampleData(codec.getInputBuffer(index)!!, 0)
                    fed = size < 0
                    codec.queueInputBuffer(index, 0, size.coerceAtLeast(0), extractor.sampleTime.coerceAtLeast(0), if (fed) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0)
                    extractor.advance()
                }
                val out = codec.dequeueOutputBuffer(info, 5_000)
                if (out == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) format(codec.outputFormat)
                if (out < 0) continue
                val sound = codec.getOutputBuffer(out)!!.order(ByteOrder.nativeOrder())
                fun add(value: Double) { sum += value * value; if (++count >= perStep) { levels += sqrt(sum / count).toFloat(); sum = 0.0; count = 0 } }
                if (float) sound.asFloatBuffer().let { while (it.hasRemaining()) add(it.get().toDouble()) }
                else sound.asShortBuffer().let { while (it.hasRemaining()) add(it.get() / 32768.0) }
                codec.releaseOutputBuffer(out, false)
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
            }
        } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: java.io.IOException) { Log.w("CadroMedia", "unreadable sound", e) } catch (e: IllegalStateException) { Log.w("CadroMedia", "unreadable sound", e) } finally {
            runCatching { codec?.stop() }
            codec?.release()
            extractor.release()
        }
        levels
    }
}
