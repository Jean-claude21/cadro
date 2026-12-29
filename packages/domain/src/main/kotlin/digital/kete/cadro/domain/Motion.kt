package digital.kete.cadro.domain

/** How a picture looks at a moment of a transition: [light] from -1 (black) to 1 (white), [zoom] from 1. */
data class Motion(val light: Float = 0f, val zoom: Float = 1f)

/** Half a transition, at each end of a shot. A short shot keeps most of its time. */
private const val HALF_MS = 260L

/** Looks at [ms] milliseconds since the start of the shot. */
fun Shot.motion(ms: Long): Motion {
    val half = minOf(HALF_MS, lengthMs / 4).coerceAtLeast(1)
    val arriving = if (arrives == Transition.CUT) 0f else 1 - (ms.toFloat() / half).coerceIn(0f, 1f)
    val leaving = if (leaves == Transition.CUT) 0f else 1 - ((lengthMs - ms).toFloat() / half).coerceIn(0f, 1f)
    val how = if (arriving > 0) arrives else leaves
    val much = maxOf(arriving, leaving).let { it * it }
    return when (how) {
        Transition.CUT -> Motion()
        Transition.FADE -> Motion(light = -much)
        Transition.FLASH -> Motion(light = much)
        Transition.ZOOM -> Motion(zoom = 1 + .35f * much)
    }
}
