package digital.kete.cadro.domain

import kotlinx.serialization.Serializable

enum class Family { SIMPLE, MOVE, SHAPE, MOOD }

/**
 * What happens between two sections. The video always keeps its length: the first ones touch both ends of the
 * cut, those that [mix] keep the last picture of the section before over the start of the next one.
 */
@Serializable
enum class Transition(val family: Family, val mixes: Boolean = true, val directed: Boolean = false, val forceful: Boolean = false) {
    CUT(Family.SIMPLE, mixes = false),
    FADE(Family.SIMPLE, mixes = false),
    FLASH(Family.SIMPLE, mixes = false),
    CROSSFADE(Family.SIMPLE),
    ZOOM(Family.MOVE, mixes = false, forceful = true),
    WHIP(Family.MOVE, directed = true, forceful = true),
    SLIDE(Family.MOVE, directed = true),
    SPIN(Family.MOVE, forceful = true),
    IRIS(Family.SHAPE),
    SPLIT(Family.SHAPE, directed = true),
    WIPE(Family.SHAPE, directed = true),
    BLUR(Family.MOOD, forceful = true),
    LEAK(Family.MOOD, forceful = true),
    BURN(Family.MOOD, forceful = true),
    GLITCH(Family.MOOD, forceful = true),
}

/** Where the picture goes. */
@Serializable
enum class Direction { LEFT, RIGHT, UP, DOWN }

/** How a transition is played: its whole length, its [strength] in percent, and where it goes. */
@Serializable
data class Pace(val ms: Long = 520, val strength: Int = 100, val direction: Direction = Direction.LEFT) {
    companion object { const val SHORTEST = 200L; const val LONGEST = 1_500L; const val STEP = 100L }
}

/** A transition with its settings. */
@Serializable
data class Passage(val kind: Transition = Transition.CUT, val pace: Pace = Pace()) {
    internal val force get() = pace.strength.coerceIn(0, 200) / 100f
}

/** The transition played as [section] arrives. */
fun Project.passageTo(section: Section): Passage = section.arrival ?: Passage(transition, pace)

/** How a picture looks at a moment of a transition: [light] from -1 (black) to 1 (white), [zoom] from 1. */
data class Motion(val light: Float = 0f, val zoom: Float = 1f)

/** Looks at [ms] milliseconds since the start of the shot. A short shot keeps most of its time. */
fun Shot.motion(ms: Long): Motion {
    fun half(passage: Passage) = minOf(passage.pace.ms / 2, lengthMs / 4).coerceAtLeast(1)
    fun touches(passage: Passage) = passage.kind != Transition.CUT && !passage.kind.mixes
    val arriving = if (!touches(arrives)) 0f else 1 - (ms.toFloat() / half(arrives)).coerceIn(0f, 1f)
    val leaving = if (!touches(leaves)) 0f else 1 - ((lengthMs - ms).toFloat() / half(leaves)).coerceIn(0f, 1f)
    val how = if (arriving > 0) arrives else leaves
    val much = maxOf(arriving, leaving).let { it * it }
    return when (how.kind) {
        Transition.FADE -> Motion(light = -much)
        Transition.FLASH -> Motion(light = much)
        Transition.ZOOM -> Motion(zoom = 1 + .35f * how.force * much)
        else -> Motion()
    }
}

/** How far this shot has replaced the one before, from 0 to 1. Null when it is alone on screen. */
fun Shot.mix(ms: Long): Float? {
    if (!arrives.kind.mixes) return null
    val at = ms.coerceAtLeast(0) / minOf(arrives.pace.ms, lengthMs / 2).coerceAtLeast(1).toFloat()
    return if (at >= 1) null else at * at * (3 - 2 * at)
}

/** The end of the section before and the start of this one, alone: enough to see what happens between the two. */
fun Project.around(sectionId: String, eachMs: Long = 1_200): Project? {
    val at = filled.indexOfFirst { it.id == sectionId }
    if (at < 1) return null
    fun Section.only(end: Boolean): Section {
        val take = take!!
        val kept = minOf(eachMs, take.keptMs)
        val short = take.copy(startMs = if (end && take.kind != TakeKind.PICTURE) take.startMs + take.keptMs - kept else take.startMs, keptMs = kept, silenced = false)
        return copy(takes = listOf(short), takeId = short.id, part = Part.CORE)
    }
    return copy(sections = listOf(filled[at - 1].only(true), filled[at].only(false)), sounds = emptyList(), showTexts = false)
}
