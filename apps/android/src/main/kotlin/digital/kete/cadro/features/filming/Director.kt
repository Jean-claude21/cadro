package digital.kete.cadro.features.filming

import digital.kete.cadro.domain.Section
import digital.kete.cadro.domain.Take
import digital.kete.cadro.domain.filming.Advice
import digital.kete.cadro.domain.filming.Coach
import digital.kete.cadro.domain.filming.Sight
import digital.kete.cadro.domain.voice.Command
import digital.kete.cadro.domain.voice.Order
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** What the person chose. [on] is the voice only: without it, the same advice is written. */
data class Guide(val on: Boolean = false, val hints: Boolean = true, val check: Boolean = true, val gaze: Boolean = false, val chain: Boolean = false, val gap: Int = 5, val prompter: Boolean = true)

/** Something the guide can say. */
sealed interface Line {
    data class Announce(val section: Section, val next: Boolean = false) : Line
    data class Fix(val advice: Advice) : Line
    data object Framed : Line
    data object Gaze : Line
}

enum class Point { LIGHT, SOUND, FRAME, SPACE }

/** What a point of the check found. [bad] ones deserve a look; none prevents filming. */
enum class Finding(val bad: Boolean = false) { GOOD, UNKNOWN, FLAT, NO_MICROPHONE, DARK(true), NOISY(true), MUTED(true), LEANING(true), LITTLE_SPACE(true) }

data class Check(val found: Map<Point, Finding> = emptyMap(), val minutes: Int = 0) {
    val over get() = found.size == Point.entries.size
    val problem get() = found.values.firstOrNull { it.bad }
}

data class Directing(val check: Check? = null, val line: Line? = null, val advice: Advice? = null, val gap: Int? = null, val away: Boolean = false, val speaking: Boolean = false, val voiceless: Boolean = false)

/** What the director needs from the phone. */
interface Surroundings {
    val now: Long
    fun sight(): Sight
    fun sound(): Finding
    /** Minutes of video that still fit. */
    fun minutes(): Int
    /** Says it aloud and returns when it is over; false when the phone has no usable voice. */
    suspend fun say(line: Line): Boolean
    suspend fun away(take: Take): Boolean?
}

/**
 * Speaks before a take, never during one. It follows the session and only calls what a person could: the voice,
 * a finger and the director have the same powers.
 */
class Director(private val session: Session, private val set: Surroundings, private val guide: () -> Guide, private val scope: CoroutineScope) {
    private val _state = MutableStateFlow(Directing())
    val state: StateFlow<Directing> = _state
    /** False while the screen is hidden or resting: nobody is there to follow advice. */
    var present = true
    private val coach = Coach()
    private var checking: Job? = null
    /** The next section starts without being asked. */
    var chained = false
        private set
    private var repeat = false
    private var deafUntil = 0L
    private var filmed: String? = null
    private val watched = HashSet<String>()

    /** [following] an earlier take of the same session: the place was checked, and a chain goes on. */
    fun start(following: Boolean = false, chained: Boolean = false) {
        this.chained = chained && guide().chain
        if (!following && guide().check && session.state.value.stage == Stage.Ready) check()
        scope.launch { session.state.map { kind(it.stage) to it.sectionId }.distinctUntilChanged().collectLatest { (kind, _) -> follow(kind) } }
    }

    fun check() {
        checking?.cancel()
        _state.update { it.copy(check = Check(minutes = set.minutes())) }
        checking = scope.launch {
            delay(FIRST_LOOK)
            Point.entries.forEach { point ->
                delay(EACH_POINT)
                val finding = find(point)
                _state.update { it.copy(check = it.check?.let { check -> check.copy(found = check.found + (point to finding)) }) }
            }
            delay(EACH_POINT)
            if (_state.value.check?.problem == null) pass()
        }
    }

    /** Leaves the check, whatever it found. */
    fun pass() { checking?.cancel(); _state.update { it.copy(check = null) } }

    private fun find(point: Point): Finding = when (point) {
        Point.LIGHT -> set.sight().lux?.let { if (it < DARK) Finding.DARK else Finding.GOOD } ?: Finding.UNKNOWN
        Point.SOUND -> set.sound()
        Point.FRAME -> set.sight().tilt.let { if (it == null) Finding.FLAT else if (kotlin.math.abs(it) > 5) Finding.LEANING else Finding.GOOD }
        Point.SPACE -> if (set.minutes() < 3) Finding.LITTLE_SPACE else Finding.GOOD
    }

    /** Its own voice must not be taken for an order. */
    val hears get() = !_state.value.speaking && set.now >= deafUntil

    /** Returns whether the order was for the director. */
    fun obey(command: Command): Boolean = when {
        command.order == Order.STOP && (chained || _state.value.gap != null) -> { hold(); true }
        command.order == Order.REPEAT && session.state.value.stage == Stage.Ready -> { repeat = true; true }
        else -> false
    }

    /** The chain waits: the next take starts when the person decides. */
    fun hold() { chained = false; _state.update { it.copy(gap = null) } }

    private suspend fun follow(kind: Kind) {
        if (kind != Kind.READY) pass()
        _state.update { it.copy(line = null, advice = null, gap = null, away = false) }
        when (kind) {
            Kind.READY -> { _state.first { it.check == null }; prepare() }
            Kind.KEPT -> afterTake()
            Kind.OTHER -> Unit
        }
    }

    private suspend fun prepare() {
        val section = session.state.value.section
        if (section == null) chained = false
        coroutineScope {
            var talk: Job? = null
            fun tell(line: Line) { talk?.cancel(); talk = launch { say(line) } }
            val began = set.now
            var told: Advice? = null
            var praised = false
            var sureSince = -1L
            if (chained) _state.update { it.copy(gap = guide().gap) }
            if (section != null) talk = launch { lookBack(); say(Line.Announce(section, chained)) } else talk = launch { lookBack() }
            while (true) {
                delay(LOOK)
                if (!present) { talk?.cancel(); continue }
                val now = set.now
                val sight = set.sight()
                val advice = if (guide().hints) coach.judge(sight, now) else null
                _state.update { it.copy(advice = advice) }
                val quiet = talk?.isActive != true
                if (repeat) { repeat = false; if (section != null) tell(Line.Announce(section)) }
                else if (quiet && advice != null && advice != told) { told = advice; tell(Line.Fix(advice)) }
                else if (quiet && advice == null && !chained && !praised && guide().hints) {
                    // Praise needs certainty: a problem just corrected, or a face well placed for a moment.
                    val sure = sight.face != null && sight.tilt != null
                    if (!sure) sureSince = -1 else if (sureSince < 0) sureSince = now
                    if (told != null || sure && now - sureSince >= 800) { praised = true; told = null; tell(Line.Framed) }
                }
                if (chained) {
                    val left = guide().gap * 1_000L - (now - began)
                    _state.update { it.copy(gap = ((left + 999) / 1_000).toInt().coerceAtLeast(0)) }
                    if (left <= 0 && talk?.isActive != true && (advice == null || left < -PATIENCE)) { talk?.cancel(); session.film(); return@coroutineScope }
                }
            }
        }
    }

    private suspend fun afterTake() {
        val now = session.state.value
        filmed = now.sectionId
        // Only a plan can be chained: without one, sections would be added for ever.
        if (guide().chain && !now.freeEnd) {
            chained = true
            delay(AFTER_TAKE)
            if (chained) session.next()
        }
        if (!chained) {
            session.state.first { it.stage == Stage.Kept(false) }
            lookBack()
        }
    }

    /** Whether the last take looked away. Said once, after it, never during. */
    private suspend fun lookBack() {
        if (!guide().gaze) return
        val take = session.state.value.project?.section(filmed.orEmpty())?.take ?: return
        if (!watched.add(take.id)) return
        if (withTimeoutOrNull(LONGEST_LOOK) { set.away(take) } != true) return
        _state.update { it.copy(away = true) }
        say(Line.Gaze)
    }

    private suspend fun say(line: Line) {
        if (!guide().on || !present) return
        _state.update { it.copy(line = line, speaking = true) }
        var spoken = false
        try { spoken = set.say(line) } finally {
            deafUntil = set.now + ECHO
            _state.update { it.copy(speaking = false, line = if (line == Line.Framed && spoken) line else null) }
        }
        if (!spoken) _state.update { it.copy(voiceless = true) }
        else if (line == Line.Framed) { delay(2_500); _state.update { if (it.line == line) it.copy(line = null) else it } }
    }

    private enum class Kind { READY, KEPT, OTHER }
    private fun kind(stage: Stage) = when (stage) { Stage.Ready -> Kind.READY; is Stage.Kept -> Kind.KEPT; else -> Kind.OTHER }

    companion object {
        const val DARK = 18f
        private const val FIRST_LOOK = 900L
        private const val EACH_POINT = 450L
        private const val LOOK = 200L
        private const val AFTER_TAKE = 2_500L
        private const val PATIENCE = 12_000L
        private const val LONGEST_LOOK = 6_000L
        private const val ECHO = 300L
    }
}
