package digital.kete.cadro.voice

import android.app.Service
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.os.RemoteException
import android.util.Log
import digital.kete.cadro.domain.voice.Word
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import java.nio.ByteOrder
import kotlin.concurrent.thread

/** Writes down what is said in a file, on the phone. */
class Transcriber(private val context: Context) {
    /** Words with their moments, in seconds since [fromMs]. Null when listening failed, even brutally. [onProgress] goes from 0 to 100. */
    suspend fun words(file: String, fromMs: Long, toMs: Long, language: String, onProgress: (Int) -> Unit = {}): List<Word>? = withContext(Dispatchers.Main) {
        val answer = CompletableDeferred<List<Word>?>()
        val found = mutableListOf<Word>()
        val inbox = Messenger(Handler(Looper.getMainLooper()) { message ->
            when (message.what) {
                TranscriptService.WORDS -> found += message.data.run {
                    val from = getDoubleArray(TranscriptService.FROM)!!
                    val to = getDoubleArray(TranscriptService.TO)!!
                    getStringArray(TranscriptService.TEXT)!!.mapIndexed { i, text -> Word(text, 1.0, from[i], to[i]) }
                }
                TranscriptService.PROGRESS -> onProgress(message.arg1)
                TranscriptService.DONE -> answer.complete(found)
                TranscriptService.FAILED -> answer.complete(null)
            }
            true
        })
        var service: Messenger? = null
        val link = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName, binder: IBinder) {
                service = Messenger(binder)
                val ask = Message.obtain(null, TranscriptService.START).apply {
                    replyTo = inbox
                    data = Bundle().apply { putString(TranscriptService.FILE, file); putLong(TranscriptService.FROM, fromMs); putLong(TranscriptService.TO, toMs); putString(TranscriptService.LANGUAGE, language) }
                }
                try { service!!.send(ask) } catch (_: RemoteException) { answer.complete(null) }
            }
            override fun onServiceDisconnected(name: ComponentName) { answer.complete(null) }
        }
        if (!context.bindService(Intent(context, TranscriptService::class.java), link, Context.BIND_AUTO_CREATE)) return@withContext null
        try { answer.await() } finally {
            runCatching { service?.send(Message.obtain(null, TranscriptService.STOP)) }
            context.unbindService(link)
        }
    }
}

/** Lives in the voice process: if recognition crashes, the app goes on. */
class TranscriptService : Service() {
    @Volatile private var turn = 0
    private var worker: Thread? = null
    private var model: Pair<String, Model>? = null

    private val inbox = Messenger(Handler(Looper.getMainLooper()) { message ->
        turn++
        if (message.what == START) write(message.replyTo, message.data, turn)
        true
    })

    override fun onBind(intent: Intent): IBinder = inbox.binder
    override fun onDestroy() { turn++; super.onDestroy() }

    private fun write(reply: Messenger, asked: Bundle, mine: Int) {
        fun send(what: Int, value: Int = 0, fill: Bundle.() -> Unit = {}) {
            try { reply.send(Message.obtain(null, what, value, 0).apply { data = Bundle().apply(fill) }) } catch (_: RemoteException) { turn++ }
        }
        val before = worker
        worker = thread(name = "transcript") {
            before?.join(3_000)
            try {
                val language = asked.getString(LANGUAGE)!!
                val ready = model?.takeIf { it.first == language }?.second ?: loadModel(this, language).also { model?.second?.close(); model = language to it }
                Recognizer(ready, Engine.RATE.toFloat()).use { recognizer ->
                    recognizer.setWords(true)
                    fun tell(json: String) {
                        val list = JSONObject(json).optJSONArray("result") ?: return
                        val words = List(list.length()) { list.getJSONObject(it) }
                        send(WORDS) {
                            putStringArray(TEXT, words.map { it.getString("word") }.toTypedArray())
                            putDoubleArray(FROM, words.map { it.getDouble("start") }.toDoubleArray())
                            putDoubleArray(TO, words.map { it.getDouble("end") }.toDoubleArray())
                        }
                    }
                    val from = asked.getLong(FROM)
                    val length = asked.getLong(TO) - from
                    var fed = 0L
                    var shown = -1
                    readSpeech(asked.getString(FILE)!!, from, asked.getLong(TO)) { samples, count ->
                        if (recognizer.acceptWaveForm(samples, count)) tell(recognizer.result)
                        fed += count
                        val percent = (fed * 100_000 / Engine.RATE / length.coerceAtLeast(1)).toInt().coerceAtMost(100)
                        if (percent != shown) { shown = percent; send(PROGRESS, percent) }
                        mine == turn
                    }
                    tell(recognizer.finalResult)
                }
                if (mine == turn) send(DONE)
            } catch (e: Exception) { Log.e("CadroVoice", "transcript stopped", e); send(FAILED) }
        }
    }

    internal companion object {
        const val START = 1
        const val STOP = 2
        const val WORDS = 10
        const val PROGRESS = 11
        const val DONE = 12
        const val FAILED = 13
        const val FILE = "file"
        const val FROM = "from"
        const val TO = "to"
        const val TEXT = "text"
        const val LANGUAGE = "language"
    }
}

/** Reads the sound of a file as the engine wants it: one channel, 16 kHz. [onBlock] returns false to stop. */
internal fun readSpeech(file: String, fromMs: Long, toMs: Long, onBlock: (ShortArray, Int) -> Boolean) {
    val extractor = MediaExtractor()
    var codec: MediaCodec? = null
    try {
        extractor.setDataSource(file)
        val track = (0 until extractor.trackCount).firstOrNull { extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)!!.startsWith("audio/") } ?: return
        extractor.selectTrack(track)
        extractor.seekTo(fromMs * 1_000, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
        val given = extractor.getTrackFormat(track)
        codec = MediaCodec.createDecoderByType(given.getString(MediaFormat.KEY_MIME)!!).apply { configure(given, null, null, 0); start() }
        var rate = given.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        var channels = given.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        var float = false
        val block = ShortArray(Engine.BLOCK)
        var filled = 0
        var sum = 0.0
        var weight = 0
        var phase = 0
        var going = true
        /** Averages what falls into each 16 kHz step: simple, and enough for speech. */
        fun add(sample: Double) {
            sum += sample; weight++; phase += Engine.RATE
            while (phase >= rate && going) {
                phase -= rate
                block[filled++] = (if (weight > 0) sum / weight else sample).coerceIn(-32768.0, 32767.0).toInt().toShort()
                if (phase < rate) { sum = 0.0; weight = 0 }
                if (filled == block.size) { going = onBlock(block, filled); filled = 0 }
            }
        }
        val info = MediaCodec.BufferInfo()
        var fed = false
        while (going) {
            if (!fed) codec.dequeueInputBuffer(5_000).takeIf { it >= 0 }?.let { index ->
                val size = extractor.readSampleData(codec.getInputBuffer(index)!!, 0)
                fed = size < 0 || extractor.sampleTime > toMs * 1_000
                codec.queueInputBuffer(index, 0, if (fed) 0 else size, extractor.sampleTime.coerceAtLeast(0), if (fed) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0)
                extractor.advance()
            }
            val out = codec.dequeueOutputBuffer(info, 5_000)
            if (out == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) codec.outputFormat.let { f ->
                rate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE); channels = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                float = f.containsKey(MediaFormat.KEY_PCM_ENCODING) && f.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
            }
            if (out < 0) continue
            val sound = codec.getOutputBuffer(out)!!.order(ByteOrder.nativeOrder())
            val next: () -> Double = if (float) sound.asFloatBuffer().let { b -> { b.get() * 32767.0 } } else sound.asShortBuffer().let { b -> { b.get().toDouble() } }
            val frames = info.size / (if (float) 4 else 2) / channels
            for (frame in 0 until frames) {
                var mixed = 0.0
                repeat(channels) { mixed += next() }
                val at = info.presentationTimeUs + frame * 1_000_000L / rate
                if (at >= fromMs * 1_000 && at < toMs * 1_000 && going) add(mixed / channels)
            }
            codec.releaseOutputBuffer(out, false)
            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
        }
        if (going && filled > 0) onBlock(block, filled)
    } finally {
        runCatching { codec?.stop() }
        codec?.release()
        extractor.release()
    }
}
