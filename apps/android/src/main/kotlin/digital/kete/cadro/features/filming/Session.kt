package digital.kete.cadro.features.filming

import digital.kete.cadro.domain.Edit
import digital.kete.cadro.domain.MAX_SECTION_MS
import digital.kete.cadro.domain.Project
import digital.kete.cadro.domain.SECOND
import digital.kete.cadro.domain.Section
import digital.kete.cadro.domain.Span
import digital.kete.cadro.domain.Take
import digital.kete.cadro.domain.TakeKind
import digital.kete.cadro.domain.filming.Projects
import digital.kete.cadro.domain.filming.Shooter
import digital.kete.cadro.domain.filming.Shooting
import digital.kete.cadro.domain.voice.Command
import digital.kete.cadro.domain.voice.Order
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

sealed interface Stage {
    data object Ready : Stage
    data class Counting(val left: Int) : Stage
    data class Recording(val leftSeconds: Int) : Stage
    /** The planned time is reached. While [canContinue], the camera still runs and nothing of the action is lost. */
    data class Kept(val canContinue: Boolean) : Stage
    data class Over(val seconds: Int) : Stage
    data object Interrupted : Stage
    data object Full : Stage
    data object Failed : Stage
    data object Finished : Stage
}

/** [sectionId] is null when the next order creates a section. */
data class Filming(val project: Project? = null, val sectionId: String? = null, val stage: Stage = Stage.Ready, val pick: Int = 5, val freeEnd: Boolean = false) {
    /** [freeEnd]: started without a plan, so a new section follows the last one. */
    val section: Section? get() = sectionId?.let { project?.section(it) }
    val live: Boolean get() = stage is Stage.Counting || stage is Stage.Recording || stage is Stage.Over
}

/** What filming needs from the phone, besides the camera. */
interface Phone {
    fun freeBytes(): Long
    /** Sounds the end of the time. Returns how long it is heard, 0 if it is off. */
    fun signal(): Long
    /** Remembers which section is being filmed, in case the app is closed meanwhile. */
    suspend fun mark(section: String?)
}

/**
 * Films section after section. Voice and touch call the same functions. It knows neither Android nor the
 * camera: both are behind ports, so every path is tested with a fake clock.
 */
class Session(
    private val projectId: String,
    private val projects: Projects,
    private val shooter: Shooter,
    private val phone: Phone,
    private val scope: CoroutineScope,
    private val countdown: Int,
    newSection: Int,
    /** Films one section and ends: what comes next belongs to somebody else. */
    private val single: Boolean = false,
    private val sectionName: (Int) -> String,
) {
    private val _state = MutableStateFlow(Filming(pick = newSection))
    val state: StateFlow<Filming> = _state

    /** Started without a plan: after each take, a new section is offered instead of the end. */
    private var free
        get() = _state.value.freeEnd
        set(value) = _state.update { it.copy(freeEnd = value) }
    private var running: Job? = null
    private var shot: Shot? = null
    /** One file ends at a time: whoever comes second waits for the take to be in its section. */
    private val ending = Mutex()

    /** The take being written. [from] is where the action starts: the camera runs a little before. */
    private class Shot(val section: String, val shooting: Shooting, val from: Long, val planned: Long) {
        var kept = planned
        val silences = mutableListOf<Span>()
        fun played() = shooting.positionMs() - from
    }

    suspend fun open(section: String? = null, blank: Boolean = false, interrupted: Boolean = false) {
        val project = projects.get(projectId) ?: return
        free = blank || project.sections.isEmpty()
        val target = section?.let(project::section) ?: if (blank) null else project.nextToFill()
        _state.update { it.copy(project = project, sectionId = target?.id, stage = if (interrupted && target != null) Stage.Interrupted else Stage.Ready) }
    }

    /** Reads the project again: something else may have changed it. */
    suspend fun refresh() {
        val project = projects.get(projectId) ?: return
        _state.update { now ->
            val section = now.sectionId?.let(project::section)
            now.copy(project = project, sectionId = if (now.live || now.stage is Stage.Kept || section?.take == null) section?.id else project.nextToFill()?.id)
        }
    }

    fun pick(seconds: Int) = _state.update { it.copy(pick = seconds) }

    fun choose(section: String?) {
        if (section == null) free = true
        if (!_state.value.live) scope.launch { settle(); _state.update { it.copy(sectionId = section, stage = Stage.Ready) } }
    }

    /** Returns whether the order made sense now. While a take runs, words belong to the video. */
    fun obey(command: Command): Boolean {
        val stage = _state.value.stage
        when (stage) {
            Stage.Ready -> when (command.order) {
                Order.FILM -> film(command.seconds)
                Order.NEXT -> skip()
                else -> return false
            }
            is Stage.Kept -> when (command.order) {
                Order.FILM -> if (command.seconds == null) next() else next(command.seconds)
                Order.NEXT -> next()
                Order.AGAIN -> again()
                Order.CONTINUE -> if (stage.canContinue) carryOn() else return false
                Order.STOP, Order.REPEAT -> return false
            }
            is Stage.Over -> if (command.order == Order.STOP) stop() else return false
            Stage.Interrupted -> if (command.order == Order.AGAIN || command.order == Order.FILM) film(command.seconds) else return false
            else -> return false
        }
        return true
    }

    fun film(seconds: Int? = null) {
        if (_state.value.live) return
        running?.cancel()
        running = scope.launch { shoot(seconds) }
    }

    fun again() = film()

    /** Moves on to the next empty section, a new one, or the end. With [seconds], films it at once. */
    fun next(seconds: Int? = null) {
        if (_state.value.live) return
        running?.cancel()
        running = scope.launch {
            settle()
            if (single) return@launch _state.update { it.copy(stage = Stage.Finished) }
            val now = _state.value
            val target = now.project?.nextToFill(now.sectionId)
            _state.update { it.copy(sectionId = target?.id, stage = if (target == null && !free && seconds == null) Stage.Finished else Stage.Ready) }
            if (seconds != null) shoot(seconds)
        }
    }

    private fun skip() = _state.update { now ->
        if (single) return@update now.copy(stage = Stage.Finished)
        val empty = now.project?.sections.orEmpty().filter { it.take == null }
        val at = now.project?.sections.orEmpty().indexOfFirst { it.id == now.sectionId }
        val target = empty.firstOrNull { now.project!!.sections.indexOf(it) > at } ?: empty.firstOrNull()
        now.copy(sectionId = target?.id ?: now.sectionId)
    }

    /** The action is not over: keeps what the camera filmed since the planned time, and goes on. */
    fun carryOn() {
        val shot = shot ?: return
        if (_state.value.stage != Stage.Kept(true)) return
        running?.cancel()
        // The order itself was just said: its moment is silenced.
        val now = shot.shooting.positionMs()
        shot.silences += Span((now - WORD_MS).coerceAtLeast(shot.from + shot.planned), now + SECOND / 4)
        running = scope.launch {
            while (true) {
                val over = shot.played() - shot.planned
                _state.update { it.copy(stage = Stage.Over((over / SECOND).toInt().coerceAtLeast(1))) }
                if (shot.played() >= MAX_SECTION_MS) break
                delay(TICK)
            }
            keepLonger(shot)
        }
    }

    /** Stops now: before the planned time the take is shorter, after it is longer. */
    fun stop() {
        val shot = shot ?: return
        running?.cancel()
        running = scope.launch {
            if (_state.value.stage is Stage.Over) keepLonger(shot) else {
                shot.kept = shot.played()
                _state.update { it.copy(stage = Stage.Kept(false)) }
                settle()
            }
        }
    }

    fun cancel() {
        if (_state.value.stage !is Stage.Counting) return
        running?.cancel()
        running = scope.launch { drop(); _state.update { it.copy(stage = Stage.Ready) } }
    }

    /** The app is left or a call arrives. A complete take is kept; an unfinished one must be filmed again. */
    fun interrupt() {
        val stage = _state.value.stage
        if (shot == null && stage !is Stage.Counting) return
        running?.cancel()
        running = scope.launch {
            when (stage) {
                is Stage.Counting, is Stage.Recording -> { drop(); _state.update { it.copy(stage = Stage.Interrupted) } }
                is Stage.Over -> shot?.let { keepLonger(it) }
                else -> { settle(); _state.update { if (it.stage is Stage.Kept) it.copy(stage = Stage.Kept(false)) else it } }
            }
        }
    }

    private suspend fun shoot(seconds: Int?) {
        settle()
        val project = _state.value.project ?: return
        val existing = _state.value.section
        if (phone.freeBytes() < ROOM) return _state.update { it.copy(stage = Stage.Full) }
        val section = if (existing == null) {
            val added = Section(name = sectionName(project.sections.size + 1), plannedMs = (seconds ?: _state.value.pick) * SECOND)
            edit(Edit.AddSection(added))
            _state.update { it.copy(sectionId = added.id) }
            added
        } else {
            if (seconds != null) edit(Edit.PlanSection(existing.id, seconds * SECOND))
            existing.copy(plannedMs = seconds?.times(SECOND) ?: existing.plannedMs)
        }
        try {
            var started: Shooting? = null
            for (left in countdown downTo 1) {
                _state.update { it.copy(stage = Stage.Counting(left)) }
                // The camera is already running when the action starts.
                if (left == minOf(countdown, EARLY)) {
                    val before = System.nanoTime()
                    started = shooter.start()
                    shot = Shot(section.id, started, 0, section.plannedMs)
                    phone.mark("$projectId/${section.id}")
                    delay((SECOND - (System.nanoTime() - before) / 1_000_000).coerceIn(0, SECOND))
                } else delay(SECOND)
            }
            val shooting = started ?: shooter.start()
            val now = Shot(section.id, shooting, shooting.positionMs(), section.plannedMs)
            shot = now
            while (true) {
                val left = now.planned - now.played()
                if (left <= 0) break
                _state.update { it.copy(stage = Stage.Recording(((left + SECOND - 1) / SECOND).toInt())) }
                delay(minOf(TICK, left))
            }
            val beep = phone.signal()
            if (beep > 0) now.silences += shooting.positionMs().let { Span(it - TICK, it + beep) }
            _state.update { it.copy(stage = Stage.Kept(true)) }
            delay(RESERVE)
            settle()
            _state.update { it.copy(stage = Stage.Kept(false)) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            drop()
            _state.update { it.copy(stage = Stage.Failed) }
        }
    }

    private suspend fun keepLonger(shot: Shot) {
        shot.kept = shot.played().coerceAtMost(MAX_SECTION_MS)
        _state.update { it.copy(stage = Stage.Kept(false)) }
        settle()
    }

    /** Ends the file and puts the take in its section. Not cancellable: a take is never lost halfway. */
    private suspend fun settle() = withContext(NonCancellable) { ending.withLock {
        val done = shot ?: return@withContext
        shot = null
        // The file is written a little after the clock: stopped at once, it would miss the last pictures of the take.
        delay((done.from + done.kept + TAIL - done.shooting.positionMs()).coerceIn(0, TAIL))
        val footage = done.shooting.stop()
        phone.mark(null)
        if (footage == null || footage.lengthMs - done.from < SHORTEST) return@withContext
        edit(
            Edit.AddTake(
                done.section,
                Take(
                    kind = TakeKind.FILMED, file = footage.file, lengthMs = footage.lengthMs, startMs = done.from,
                    keptMs = done.kept.coerceIn(SHORTEST, footage.lengthMs - done.from), hasSound = footage.hasSound, silences = done.silences.toList(),
                ),
            ),
        )
    } }

    private suspend fun drop() = withContext(NonCancellable) {
        val lost = shot ?: return@withContext
        shot = null
        lost.shooting.drop()
        phone.mark(null)
    }

    private suspend fun edit(edit: Edit) {
        val project = projects.edit(projectId, edit) ?: return
        _state.update { it.copy(project = project) }
    }

    /** Ends properly when the screen is left. */
    suspend fun close() { running?.cancel(); if (_state.value.live) drop() else settle() }

    companion object {
        /** The camera runs this many seconds before the action. */
        const val EARLY = 2
        /** After the planned time the camera goes on this long, so that "continue" loses nothing. */
        const val RESERVE = 6 * SECOND
        const val TICK = 100L
        /** What is filmed past the end of a take, at least. */
        const val TAIL = 300L
        private const val WORD_MS = 1_300L
        private const val SHORTEST = 300L
        /** About one minute of video, with some margin for the export. */
        const val ROOM = 300L * 1024 * 1024
    }
}
