package digital.kete.cadro.voice

import android.annotation.SuppressLint
import android.app.Service
import android.content.Intent
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.os.RemoteException
import android.util.Log
import org.vosk.Model
import kotlin.concurrent.thread
import kotlin.math.sqrt

/** Listens in its own process and sends decisions to the app. Sound is neither kept nor sent. */
class VoiceService : Service() {
    private var reply: Messenger? = null
    @Volatile private var turn = 0
    private var worker: Thread? = null
    private var model: Pair<String, Model>? = null

    private val inbox = Messenger(Handler(Looper.getMainLooper()) { message ->
        when (message.what) {
            START -> { reply = message.replyTo; listen(message.data.getString(LANGUAGE)!!) }
            STOP -> turn++
        }
        true
    })

    override fun onBind(intent: Intent): IBinder = inbox.binder
    override fun onDestroy() { turn++; super.onDestroy() }

    private fun listen(language: String) {
        val mine = ++turn
        val before = worker
        worker = thread(name = "voice") {
            before?.join(3_000)
            try {
                val ready = model?.takeIf { it.first == language }?.second ?: loadModel(this, language).also { model?.second?.close(); model = language to it }
                if (mine == turn) hear(ready, language, mine)
            } catch (e: Exception) {
                Log.e(TAG, "listening stopped", e)
                if (mine == turn) send(FAILED)
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun hear(model: Model, language: String, mine: Int) {
        var source = 0
        var lost = false
        while (mine == turn) {
            val size = maxOf(AudioRecord.getMinBufferSize(Engine.RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT), Engine.RATE)
            val record = AudioRecord(SOURCES[source], Engine.RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, size)
            try {
                check(record.state == AudioRecord.STATE_INITIALIZED) { "microphone not available" }
                record.startRecording()
                if (source == 0 && !lost) send(READY)
                Engine(model, language).use { engine ->
                    val block = ShortArray(Engine.BLOCK)
                    var silent = 0
                    var blocks = 0
                    while (mine == turn) {
                        val n = record.read(block, 0, block.size)
                        check(n >= 0) { "microphone read error $n" }
                        val loudness = sqrt(block.take(n).sumOf { it.toDouble() * it } / maxOf(n, 1)) / Short.MAX_VALUE
                        // Pure zeros mean that the phone gives the microphone to the camera only: try to share its source.
                        silent = if (loudness == 0.0) silent + 1 else 0
                        if (silent == 40) break
                        // The camera gave the microphone back.
                        if (lost && loudness > 0) { lost = false; send(READY) }
                        if (++blocks % 5 == 0) send(LEVEL) { putFloat(VALUE, loudness.toFloat()) }
                        engine.feed(block, n)?.let { heard ->
                            send(HEARD) {
                                putString(TEXT, heard.text)
                                heard.command?.let { putString(ORDER, it.order.name); putInt(SECONDS, it.seconds ?: 0) }
                            }
                        }
                    }
                }
            } finally {
                runCatching { record.stop() }
                record.release()
            }
            // Nothing from any source: say it once, and keep trying, because it may come back after the take.
            if (++source == SOURCES.size) { source = 0; if (!lost && mine == turn) { lost = true; send(FAILED) } }
        }
    }

    private fun send(what: Int, fill: Bundle.() -> Unit = {}) {
        try { reply?.send(Message.obtain(null, what).apply { data = Bundle().apply(fill) }) } catch (_: RemoteException) { turn++ }
    }

    internal companion object {
        const val TAG = "CadroVoice"
        const val START = 1
        const val STOP = 2
        const val READY = 10
        const val HEARD = 11
        const val LEVEL = 12
        const val FAILED = 13
        const val LANGUAGE = "language"
        const val TEXT = "text"
        const val ORDER = "order"
        const val SECONDS = "seconds"
        const val VALUE = "value"
        private val SOURCES = listOf(MediaRecorder.AudioSource.VOICE_RECOGNITION, MediaRecorder.AudioSource.CAMCORDER)
    }
}
