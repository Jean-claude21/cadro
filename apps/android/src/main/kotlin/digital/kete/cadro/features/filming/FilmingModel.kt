package digital.kete.cadro.features.filming

import android.media.AudioManager
import android.media.ToneGenerator
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import digital.kete.cadro.Tools
import digital.kete.cadro.domain.SECOND
import digital.kete.cadro.domain.voice.Command
import digital.kete.cadro.voice.Listening
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class Hearing { STARTING, ON, OFF, NOISE, FAILED }

/** What surrounds the filming itself: the voice, the rest of the screen, the noise. */
data class Around(val hearing: Hearing = Hearing.STARTING, val asleep: Boolean = false, val unclear: Boolean = false, val cameraReady: Boolean = false)

class FilmingModel(private val tools: Tools, val projectId: String, section: String?, blank: Boolean, interrupted: Boolean, private val language: String, sectionName: (Int) -> String) : ViewModel() {
    val camera = tools.camera()
    private val _around = MutableStateFlow(Around())
    val around: StateFlow<Around> = _around
    private val _session = MutableStateFlow<Session?>(null)
    val session: StateFlow<Session?> = _session
    private var rest: Job? = null
    private var wanted = false
    private val tone by lazy { runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 90) }.getOrNull() }

    init {
        viewModelScope.launch {
            val settings = tools.settings.get()
            wanted = settings.voice && tools.canListen()
            val phone = object : Phone {
                override fun freeBytes() = tools.media.free()
                override fun signal(): Long = if (settings.endSignal && tone?.startTone(ToneGenerator.TONE_PROP_ACK, SIGNAL_MS) == true) SIGNAL_MS + 100L else 0L
                override suspend fun mark(section: String?) = tools.settings.change { it.copy(filming = section.orEmpty()) }
            }
            val own = Session(projectId, tools.projects, camera, phone, viewModelScope, settings.countdown, settings.newSection, sectionName)
            own.open(section, blank, interrupted)
            _session.value = own
            tools.settings.change { it.copy(filming = "") }
            listen()
            launch { tools.voice.state.collect { state -> _around.update { it.copy(hearing = if (!wanted) Hearing.OFF else when (state) { Listening.ON -> Hearing.ON; Listening.FAILED -> Hearing.FAILED; else -> Hearing.STARTING }) } } }
            launch { tools.voice.orders.collect(::obey) }
            launch { tools.voice.unclear.collectLatest { _around.update { it.copy(unclear = true) }; delay(2_500); _around.update { it.copy(unclear = false) } } }
            launch { watchNoise() }
            launch { own.state.map { it.stage to it.sectionId }.distinctUntilChanged().collect { touch() } }
        }
    }

    /** Listens while the screen is visible. */
    fun listen() { if (wanted) tools.voice.start(language) }
    fun deafen() = tools.voice.stop()

    private fun obey(command: Command) { if (_session.value?.obey(command) == true) touch() }

    /** Any sign of life wakes the screen and pushes the rest back. */
    fun touch() {
        _around.update { it.copy(asleep = false) }
        rest?.cancel()
        rest = viewModelScope.launch {
            delay(REST)
            val stage = _session.value?.state?.value?.stage
            if (stage is Stage.Kept) _session.value?.next()
            // Without a voice to wake it, a black screen would only be in the way.
            if ((stage == Stage.Ready || stage is Stage.Kept) && _around.value.hearing == Hearing.ON) _around.update { it.copy(asleep = true) }
        }
    }

    private suspend fun watchNoise() {
        var loud = 0
        tools.voice.level.collect { level ->
            loud = if (level > NOISY) (loud + 1).coerceAtMost(24) else (loud - 1).coerceAtLeast(0)
            _around.update {
                if (it.hearing == Hearing.ON && loud >= 16) it.copy(hearing = Hearing.NOISE) else if (it.hearing == Hearing.NOISE && loud == 0) it.copy(hearing = Hearing.ON) else it
            }
        }
    }

    fun cameraReady(ready: Boolean) = _around.update { it.copy(cameraReady = ready) }

    fun freeSpace(then: () -> Unit) = viewModelScope.launch { tools.store.dropOldTakes(); _session.value?.refresh(); then() }

    override fun onCleared() {
        deafen()
        tone?.release()
        val last = _session.value
        // The take being written must end even though this screen is gone.
        tools.scope.launch { last?.close(); camera.close(); tools.settings.change { it.copy(filming = "") } }
    }

    private companion object {
        const val SIGNAL_MS = 300
        const val REST = 45 * SECOND
        const val NOISY = 0.12f
    }
}
