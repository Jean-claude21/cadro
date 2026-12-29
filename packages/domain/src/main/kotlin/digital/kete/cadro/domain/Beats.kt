package digital.kete.cadro.domain

import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.roundToLong

/** The pulse of a music: one beat every [everyMs], the first at [firstMs] in its file. */
data class Beats(val everyMs: Double, val firstMs: Double) {
    /** The beat nearest to [ms] in the file. */
    fun near(ms: Long): Long = (firstMs + ((ms - firstMs) / everyMs).roundToLong() * everyMs).roundToLong()
    val perMinute: Int get() = (60_000 / everyMs).roundToLong().toInt()
}

/**
 * Listens for a regular pulse in loudness [levels], one every [stepMs]. Null when there is none to rely on:
 * saying nothing is better than cutting beside the music.
 */
fun beats(levels: List<Float>, stepMs: Long): Beats? {
    if (levels.size * stepMs < 6 * SECOND) return null
    val loud = levels.map { ln(1e-3f + it) }
    // What counts is a sound that starts, not one that lasts.
    val rises = FloatArray(loud.size) { i -> if (i == 0) 0f else (loud[i] - loud[i - 1]).coerceAtLeast(0f) }
    val mean = rises.average().toFloat()
    val centred = FloatArray(rises.size) { rises[it] - mean }
    val whole = centred.sumOf { (it * it).toDouble() }
    if (whole < 1e-3 * rises.size) return null
    fun alike(lag: Int): Double = (lag until centred.size).sumOf { (centred[it] * centred[it - lag]).toDouble() } / whole * centred.size / (centred.size - lag)
    val lags = (SHORTEST_BEAT / stepMs).toInt()..(LONGEST_BEAT / stepMs).toInt()
    val scores = lags.associateWith { lag -> maxOf(alike(lag - 1), alike(lag), alike(lag + 1)) + .5 * maxOf(alike(2 * lag - 1), alike(2 * lag), alike(2 * lag + 1)) }
    val best = scores.maxBy { it.value }
    // Twice slower is as regular: the faster pulse wins when it is nearly as clear.
    val lag = lags.firstOrNull { abs(it * 2 - best.key) <= 1 && scores.getValue(it) > best.value * .8 } ?: best.key
    if (alike(lag).let { maxOf(it, alike(lag - 1), alike(lag + 1)) } < SURE) return null
    // The step is coarse: the exact pace and the first beat are those that meet the most sounds over the whole music.
    var found: Beats? = null
    var most = 0.0
    var every = (lag - 1.0) * stepMs
    while (every <= (lag + 1.0) * stepMs) {
        var first = 0.0
        while (first < every) {
            var sum = 0.0
            var count = 0
            var at = first
            while (at < rises.size * stepMs) { sum += rises[(at / stepMs).toInt().coerceAtMost(rises.size - 1)]; count++; at += every }
            if (sum / count > most) { most = sum / count; found = Beats(every, first) }
            first += stepMs / 2.0
        }
        every += stepMs / 20.0
    }
    return found?.takeIf { most > mean * 3 }
}

private const val SHORTEST_BEAT = 330L
private const val LONGEST_BEAT = 1_000L
private const val SURE = .3

/** Cuts moved onto the music: how many move, by how much at most, and how long the video becomes. */
data class OnBeat(val edits: List<Edit>, val moved: Int, val mostMs: Long, val lengthMs: Long)

/** What it takes for every section to end on a beat of [music]. Null when nothing has to move. */
fun Project.onBeat(music: Sound, beats: Beats): OnBeat? {
    var before = 0L
    var now = 0L
    var moved = 0
    var most = 0L
    val edits = mutableListOf<Edit>()
    fun beat(ms: Long) = beats.near(ms - music.atMs + music.fromMs) - music.fromMs + music.atMs
    sections.forEach { section ->
        before += section.lengthMs
        // Aims at where the cut was, so that small changes never add up.
        var end = beat(before)
        while (end - now > section.maxMs) end = beat(end - beats.everyMs.roundToLong())
        while (end - now < SECOND) end = beat(end + beats.everyMs.roundToLong())
        val length = end - now
        if (length > section.maxMs) { now += section.lengthMs; return@forEach }
        if (abs(length - section.lengthMs) >= 20) edits += Edit.SetLength(section.id, length)
        if (abs(end - before) >= 20) { moved++; most = maxOf(most, abs(end - before)) }
        now = end
    }
    return if (edits.isEmpty()) null else OnBeat(edits, moved, most, now)
}
