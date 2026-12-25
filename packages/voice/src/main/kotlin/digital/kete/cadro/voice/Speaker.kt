package digital.kete.cadro.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale

/** The phone's own voice, only when it works without network. Used from the main thread. */
class Speaker(private val context: Context) {
    private var engine: TextToSpeech? = null
    private var ready: CompletableDeferred<Boolean>? = null
    private var language = ""
    private var able = false
    private var number = 0
    @Volatile private var now: Pair<String, CompletableDeferred<Unit>>? = null

    /** The person would hear nothing. */
    val silent get() = context.getSystemService(AudioManager::class.java).getStreamVolume(AudioManager.STREAM_MUSIC) == 0

    /** Says [text] and returns when it is over. False when this phone has no voice for the language. */
    suspend fun say(text: String, language: String): Boolean {
        val voice = prepare(language) ?: return false
        hush()
        val id = "line${++number}"
        val over = CompletableDeferred<Unit>()
        now = id to over
        if (voice.speak(text, TextToSpeech.QUEUE_FLUSH, null, id) != TextToSpeech.SUCCESS) { now = null; return false }
        try { withTimeoutOrNull(LONGEST_MS) { over.await() } } finally { if (now?.first == id) hush() }
        return true
    }

    fun hush() {
        val talking = now ?: return
        now = null
        engine?.stop()
        talking.second.complete(Unit)
    }

    fun close() { hush(); engine?.shutdown(); engine = null; ready = null; language = "" }

    private suspend fun prepare(wanted: String): TextToSpeech? {
        val answer = ready ?: CompletableDeferred<Boolean>().also { given ->
            ready = given
            engine = TextToSpeech(context) { given.complete(it == TextToSpeech.SUCCESS) }
        }
        if (withTimeoutOrNull(START_MS) { answer.await() } != true) return null
        val own = engine ?: return null
        if (language != wanted) {
            language = wanted
            able = choose(own, wanted)
            own.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            own.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(id: String) = Unit
                override fun onDone(id: String) = end(id)
                override fun onStop(id: String, interrupted: Boolean) = end(id)
                @Deprecated("Deprecated in Java") override fun onError(id: String) = end(id)
                override fun onError(id: String, code: Int) = end(id)
            })
        }
        return own.takeIf { able }
    }

    private fun end(id: String) { now?.takeIf { it.first == id }?.second?.complete(Unit) }

    /** Some phones only offer voices that send the text to a server: those are not used. */
    private fun choose(engine: TextToSpeech, wanted: String): Boolean = try {
        val voice = engine.voices.orEmpty()
            .filter { it.locale.language == Locale.forLanguageTag(wanted).language && !it.isNetworkConnectionRequired && TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in it.features }
            .maxByOrNull { it.quality * 10 + if (it.locale.country == HOME[wanted]) 1 else 0 }
        if (voice == null) Log.w(TAG, "no $wanted voice without network")
        voice != null && engine.setVoice(voice) == TextToSpeech.SUCCESS
    } catch (e: Exception) { Log.w(TAG, "the phone's voice cannot be used", e); false }

    private companion object {
        const val TAG = "CadroSpeaker"
        const val START_MS = 4_000L
        const val LONGEST_MS = 20_000L
        val HOME = mapOf("fr" to "FR", "en" to "US")
    }
}
