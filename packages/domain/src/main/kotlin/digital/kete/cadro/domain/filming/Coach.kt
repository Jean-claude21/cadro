package digital.kete.cadro.domain.filming

import kotlin.math.abs
import kotlin.math.log2
import kotlin.math.pow

/** A face inside the vertical picture: 0 is the top or the left, 1 the bottom or the right. */
data class Face(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val height get() = bottom - top
}

/** What the phone knows about the picture. Null means that it does not know, and then nothing is said. */
data class Sight(
    /** Degrees, positive when the phone leans to the right as seen by who looks at its screen. Null when it lies flat. */
    val tilt: Float? = null,
    val face: Face? = null,
    val lux: Float? = null,
)

/** From the most to the least annoying: only one is given at a time. */
enum class Advice { TILT, HEAD, DARK }

/**
 * Turns what the phone sees into at most one piece of advice. An advice comes only after its cause has lasted,
 * and leaves only once it is clearly corrected: it never blinks.
 */
class Coach {
    private val since = HashMap<Advice, Long>()
    private val active = HashSet<Advice>()
    private var lastFace: Pair<Face, Long>? = null

    fun judge(sight: Sight, now: Long): Advice? {
        sight.face?.let { lastFace = it to now }
        Advice.entries.forEach { advice ->
            val wrong = when (advice) {
                Advice.TILT -> sight.tilt?.let { abs(it) > if (advice in active) 2.5f else 5f } ?: false
                Advice.HEAD -> cut(sight, now, advice in active)
                Advice.DARK -> sight.lux?.let { it < if (advice in active) 32f else 18f } ?: false
            }
            if (wrong == (advice in active)) { since.remove(advice); return@forEach }
            val from = since.getOrPut(advice) { now }
            if (now - from >= if (wrong) RAISE_MS else CLEAR_MS) { if (wrong) active += advice else active -= advice; since.remove(advice) }
        }
        return Advice.entries.firstOrNull { it in active }
    }

    /** A head that leaves by the top stops being recognised: the last place it was seen still counts for a while. */
    private fun cut(sight: Sight, now: Long, already: Boolean): Boolean {
        val face = sight.face ?: lastFace?.takeIf { now - it.second < GONE_MS && it.first.top < .03f }?.first ?: return false
        // The rectangle stops at the forehead: the hair is above it.
        return face.top - face.height * HAIR < if (already) .03f else 0f
    }

    private companion object {
        const val RAISE_MS = 900L
        const val CLEAR_MS = 500L
        const val GONE_MS = 5_000L
        const val HAIR = .2f
    }
}

/** How bright the place is, from what the camera chose: exposure in seconds, sensitivity, aperture. */
fun lux(exposure: Double, iso: Int, aperture: Float): Float = (2.5 * 2.0.pow(log2(aperture * aperture / exposure) - log2(iso / 100.0))).toFloat()

/**
 * Puts a face found on the sensor into the picture, 9:16 or 16:9. The sensor lies on its side in a standing phone: [rotation] is what
 * turns its picture upright, clockwise. [width] and [height] are the part of the sensor in use, faces are relative to it.
 */
fun upright(left: Float, top: Float, right: Float, bottom: Float, width: Float, height: Float, rotation: Int): Face {
    // The video keeps the middle of the sensor, in 16:9.
    val w = minOf(width, height * 16 / 9)
    val h = minOf(height, width * 9 / 16)
    fun along(x: Float) = (x - (width - w) / 2) / w
    fun across(y: Float) = (y - (height - h) / 2) / h
    return when (rotation) {
        0 -> Face(along(left), across(top), along(right), across(bottom))
        180 -> Face(1 - along(right), 1 - across(bottom), 1 - along(left), 1 - across(top))
        270 -> Face(across(top), 1 - along(right), across(bottom), 1 - along(left))
        else -> Face(1 - across(bottom), along(left), 1 - across(top), along(right))
    }
}

/** How much the picture leans when the phone leans by [phone] degrees and the screen is turned by [quarters] of a turn. */
fun leanOf(phone: Float?, quarters: Int): Float? = phone?.let { ((it + quarters * 90 + 540) % 360) - 180 }

/** From how a head is turned (sideways, then up or down, in degrees) in a few pictures. In doubt, null. */
fun looksAway(turns: List<Pair<Float, Float>>, pictures: Int): Boolean? =
    if (turns.size * 2 <= pictures) null else turns.count { (side, height) -> abs(side) > 22 || abs(height) > 22 } * 3 >= turns.size * 2
