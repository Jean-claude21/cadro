package digital.kete.cadro.features.filming

import android.media.AudioManager
import android.media.ToneGenerator
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import digital.kete.cadro.Tools
import digital.kete.cadro.domain.Project
import digital.kete.cadro.domain.SECOND
import digital.kete.cadro.domain.Take
import digital.kete.cadro.domain.TakeKind
import digital.kete.cadro.domain.filming.Sight
import digital.kete.cadro.domain.filming.leanOf
import digital.kete.cadro.domain.voice.Command
import digital.kete.cadro.voice.Listening
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class Hearing { STARTING, ON, OFF, NOISE, FAILED }

/** What surrounds the filming itself: the voice, the rest of the screen, the noise. */
data class Around(val hearing: Hearing = Hearing.STARTING, val asleep: Boolean = false, val unclear: Boolean = false, val cameraReady: Boolean = false)

class FilmingModel(private val tools: Tools, val projectId: String, section: String?, blank: Boolean, interrupted: Boolean, private val language: String, sectionName: (Int) -> String, private val batch: Batched?, private val words: (Line, Int) -> String) : ViewModel() {
    val camera = tools.camera()
    private val _around = MutableStateFlow(Around())
    val around: StateFlow<Around> = _around
    private val _session = MutableStateFlow<Session?>(null)
    val session: StateFlow<Session?> = _session
    private val _director = MutableStateFlow<Director?>(null)
    val director: StateFlow<Director?> = _director
    /** Null until the person has said whether the phone may speak. */
    private val _asked = MutableStateFlow<Boolean?>(null)
    val asked: StateFlow<Boolean?> = _asked
    private val _guide = MutableStateFlow(Guide())
    val guide: StateFlow<Guide> = _guide
    val tilt = MutableStateFlow<Float?>(null)
    private val _ghosts = MutableStateFlow<List<Ghost>>(emptyList())
    val ghosts: StateFlow<List<Ghost>> = _ghosts
    private var loudness = 0f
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
            val own = Session(projectId, tools.projects, camera, phone, viewModelScope, settings.countdown, settings.newSection, batch != null, sectionName)
            own.open(section, blank, interrupted)
            _session.value = own
            _guide.value = guideOf(settings)
            _asked.value = settings.guideAsked
            launch { tools.settings.settings.collect { _guide.value = guideOf(it); _asked.value = it.guideAsked } }
            launch { tools.leaning().collect { tilt.value = leanOf(it, camera.turned) } }
            tools.settings.change { it.copy(filming = "") }
            listen()
            launch { tools.voice.state.collect { state -> _around.update { it.copy(hearing = if (!wanted) Hearing.OFF else when (state) { Listening.ON -> Hearing.ON; Listening.FAILED -> Hearing.FAILED; else -> Hearing.STARTING }) } } }
            launch { tools.voice.orders.collect(::obey) }
            launch { tools.voice.unclear.collectLatest { _around.update { it.copy(unclear = true) }; delay(2_500); _around.update { it.copy(unclear = false) } } }
            launch { watchNoise() }
            launch { own.state.map { it.stage to it.sectionId }.distinctUntilChanged().collect { touch() } }
            launch { own.state.map { it.sectionId to it.project?.filled?.size }.distinctUntilChanged().collect { _ghosts.value = ghostsFor(own.state.value) } }
            val director = Director(own, surroundings(), { _guide.value }, viewModelScope)
            launch { _around.map { it.asleep }.distinctUntilChanged().collect { director.present = !it && visible } }
            // What the guide would say before the answer, or before the camera shows anything, would be lost.
            _asked.first { it == true }
            _around.first { it.cameraReady }
            _director.value = director
            director.start(batch != null && batch.at > 1, batch?.chained == true)
        }
    }

    private var visible = false

    /** Listens while the screen is visible. */
    fun listen() { visible = true; _director.value?.present = !_around.value.asleep; if (wanted) { listening = this; tools.voice.start(language) } }
    fun deafen() { visible = false; _director.value?.present = false; tools.speaker.hush(); if (listening === this) { listening = null; tools.voice.stop() } }

    private fun obey(command: Command) {
        val director = _director.value
        if (director?.hears == false) return
        if (director?.obey(command) == true || _session.value?.obey(command) == true) touch()
    }

    fun answer(aloud: Boolean) { viewModelScope.launch { tools.settings.change { it.copy(guide = aloud, guideAsked = true) } } }

    fun phrase(line: Line) = words(line, side(true))

    /** Where to turn the phone: -1 left, 1 right. Aloud, 0 with the back camera: nobody knows on which side the person stands. */
    private fun side(written: Boolean) = if (!written && !camera.front) 0 else if ((tilt.value ?: 0f) > 0) -1 else 1

    private fun guideOf(s: digital.kete.cadro.storage.Settings) = Guide(s.guide, s.hints, s.check, s.gaze, s.chain, s.gap, s.prompter)

    private fun surroundings() = object : Surroundings {
        override val now get() = android.os.SystemClock.elapsedRealtime()
        override fun sight(): Sight = camera.seen.value.copy(tilt = tilt.value)
        override fun sound() = when {
            !tools.canListen() -> Finding.NO_MICROPHONE
            loudness > LOUD -> Finding.NOISY
            _guide.value.on && tools.speaker.silent -> Finding.MUTED
            _around.value.hearing == Hearing.ON || _around.value.hearing == Hearing.NOISE -> Finding.GOOD
            else -> Finding.UNKNOWN
        }
        override fun minutes() = ((tools.media.free() - Session.ROOM).coerceAtLeast(0) / MINUTE_BYTES).toInt()
        override suspend fun say(line: Line) = tools.speaker.say(words(line, side(false)), language)
        override suspend fun away(take: Take) = tools.vision.away(take)
    }

    /** The same section filmed before, the section before it, then the latest other videos. */
    private suspend fun ghostsFor(state: Filming): List<Ghost> {
        val project = state.project ?: return emptyList()
        val at = project.sections.indexOfFirst { it.id == state.sectionId }.let { if (it < 0) project.sections.size else it }
        val same = state.section?.take?.let { Ghost(it.file, Origin.SAME, state.section!!.name) }
        val before = project.sections.take(at).lastOrNull { it.take != null }?.let { Ghost(it.take!!.file, Origin.BEFORE, it.name) }
        val others = tools.store.projects.first().filter { it.id != project.id }.mapNotNull { other -> other.ghost() }.take(3)
        return listOfNotNull(same, before) + others
    }

    private fun Project.ghost() = filled.firstOrNull { it.take!!.kind == TakeKind.FILMED }?.let { Ghost(it.take!!.file, Origin.OTHER, title) }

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
            loudness = loudness * .7f + level * .3f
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
        tools.scope.launch { last?.close(); camera.close() }
    }

    private companion object {
        /** Who the voice works for: a screen that closes late must not silence the next one. */
        var listening: FilmingModel? = null
        const val SIGNAL_MS = 300
        const val REST = 45 * SECOND
        const val NOISY = 0.12f
        /** Talk is still understood here, but the video would suffer. */
        const val LOUD = 0.09f
        /** One minute in full HD. */
        const val MINUTE_BYTES = 130L * 1024 * 1024
    }
}
