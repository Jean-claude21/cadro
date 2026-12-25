package digital.kete.cadro.voice

import android.content.Context
import digital.kete.cadro.domain.voice.Heard
import digital.kete.cadro.domain.voice.Judge
import digital.kete.cadro.domain.voice.Phrases
import digital.kete.cadro.domain.voice.Word
import org.json.JSONArray
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import java.io.File

/** Copies the bundled model once, then loads it. Slow: call it from a background thread. */
internal fun loadModel(context: Context, language: String): Model {
    val target = File(context.noBackupFilesDir, "voice-$language-1")
    val done = File(target, ".done")
    if (!done.exists()) {
        target.deleteRecursively()
        fun copy(path: String, to: File) {
            val children = context.assets.list(path).orEmpty()
            if (children.isEmpty()) context.assets.open(path).use { from -> to.outputStream().use { from.copyTo(it) } }
            else { to.mkdirs(); children.forEach { copy("$path/$it", File(to, it)) } }
        }
        copy("voice-$language", target)
        done.createNewFile()
    }
    return Model(target.path)
}

/** Turns 16 kHz mono sound into decisions, without network. One thread feeds it. */
internal class Engine(model: Model, language: String) : AutoCloseable {
    private val phrases = Phrases.of(language)
    private val judge = Judge(phrases)
    private val recognizer = Recognizer(model, RATE.toFloat(), JSONArray(phrases.all.keys + Judge.UNKNOWN).toString()).apply { setWords(true) }
    private var fed = 0L
    private var partial = ""
    private var since = 0.0

    /** Feeds a short block (about 0.1 s) and returns what it completed, if anything. */
    fun feed(samples: ShortArray, count: Int = samples.size): Heard? {
        fed += count
        val now = fed.toDouble() / RATE
        if (recognizer.acceptWaveForm(samples, count)) {
            partial = ""
            return judge.judge(words(recognizer.result), now)
        }
        val text = JSONObject(recognizer.partialResult).optString("partial")
        if (text != partial) { partial = text; since = now }
        val wait = judge.patience(text) ?: return null
        if (now - since < wait - 1e-6) return null
        // The sentence looks complete and has stopped changing: decide now instead of waiting for silence.
        return judge.judge(words(recognizer.finalResult), now).also { recognizer.reset(); partial = "" }
    }

    private fun words(json: String): List<Word> {
        val array = JSONObject(json).optJSONArray("result") ?: return emptyList()
        return List(array.length()) { i -> array.getJSONObject(i).let { Word(it.getString("word"), it.getDouble("conf"), it.getDouble("start"), it.getDouble("end")) } }
    }

    override fun close() = recognizer.close()

    companion object {
        const val RATE = 16_000
        const val BLOCK = 1_600
    }
}
