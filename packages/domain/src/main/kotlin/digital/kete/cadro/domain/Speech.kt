package digital.kete.cadro.domain

import digital.kete.cadro.domain.voice.Word
import kotlinx.serialization.Serializable

/** A line of what is said, in file time: moving or trimming what holds it never shifts it. */
@Serializable
data class Caption(val fromMs: Long, val toMs: Long, val text: String, /** When each word starts. */ val words: List<Long> = emptyList()) {
    /** Which word is being said at [ms]. A corrected line shares its time between its words, by their length. */
    fun wordAt(ms: Long): Int {
        val said = text.trim().split(blank)
        if (words.size == said.size) return words.indexOfLast { it <= ms }.coerceAtLeast(0)
        val whole = said.sumOf { it.length + 1 }
        val reached = (ms - fromMs).coerceAtLeast(0) * whole / (toMs - fromMs).coerceAtLeast(1)
        var length = 0
        return said.indexOfFirst { length += it.length + 1; length > reached }.let { if (it < 0) said.lastIndex else it }
    }

    /** The same line in another time. */
    fun timed(time: (Long) -> Long) = copy(fromMs = time(fromMs), toMs = time(toMs), words = words.map(time))
}

/** How the words of a caption come. */
@Serializable
enum class CaptionMotion { LINE, WORD, REVEAL }

private val blank = Regex("""\s+""")

private const val LINE = 34
private const val PAUSE_MS = 550L
private const val LINGER_MS = 300L

/** Groups words into lines short enough to be read at a glance, and breaks where the person breathes. [offsetMs] is where listening began. */
fun captions(words: List<Word>, offsetMs: Long = 0): List<Caption> {
    val lines = mutableListOf<MutableList<Word>>()
    words.filter { it.text.isNotBlank() && it.text != "[unk]" }.forEach { word ->
        val line = lines.lastOrNull()
        val fits = line != null && line.sumOf { it.text.length + 1 } + word.text.length <= LINE && (word.start - line.last().end) * 1_000 < PAUSE_MS
        if (fits) line!! += word else lines += mutableListOf(word)
    }
    return lines.mapIndexed { i, line ->
        val from = (line.first().start * 1_000).toLong()
        val end = (line.last().end * 1_000).toLong() + LINGER_MS
        val next = lines.getOrNull(i + 1)?.let { (it.first().start * 1_000).toLong() } ?: Long.MAX_VALUE
        val pause = i == 0 || (line.first().start - lines[i - 1].last().end) * 1_000 >= PAUSE_MS
        val text = line.joinToString(" ") { it.text }
        Caption(from + offsetMs, minOf(end, next) + offsetMs, if (pause) text.replaceFirstChar { it.uppercase() } else text, line.map { (it.start * 1_000).toLong() + offsetMs })
    }
}

/** What was dictated, as a text: a full stop where the person took their time. */
fun dictated(words: List<Word>): String {
    val text = StringBuilder()
    words.filter { it.text != "[unk]" && it.text.isNotBlank() }.let { all ->
        all.forEachIndexed { i, word ->
            val rests = i > 0 && word.start - all[i - 1].end >= .9
            if (rests) text.append(". ") else if (i > 0) text.append(' ')
            text.append(if (i == 0 || rests) word.text.replaceFirstChar { it.uppercase() } else word.text)
        }
    }
    return text.toString()
}

private const val SHORTEST_CUT_MS = 500L
private const val BREATH_MS = 180L

/**
 * What can be removed between [fromMs] and [toMs] because nobody speaks. A breath is kept around words.
 * Nothing is proposed when no voice stands out: a gesture without a word is not a silence.
 */
fun silentParts(levels: List<Float>, stepMs: Long, fromMs: Long, toMs: Long): List<Span> {
    val part = levels.subList((fromMs / stepMs).toInt().coerceIn(0, levels.size), (toMs / stepMs).toInt().coerceIn(0, levels.size))
    if (part.size < 10) return emptyList()
    val sorted = part.sorted()
    val floor = sorted[part.size / 10]
    val peak = sorted[part.size * 95 / 100]
    if (peak < .02f || peak < floor * 3) return emptyList()
    val speech = speechSpans(part, stepMs, threshold = floor + (peak - floor) * .12f, joinMs = 300).map { Span(it.fromMs + fromMs, it.toMs + fromMs) }
    if (speech.isEmpty()) return emptyList()
    val edges = listOf(fromMs) + speech.flatMap { listOf(it.fromMs - BREATH_MS, it.toMs + BREATH_MS) } + toMs
    return edges.chunked(2).map { (from, to) -> Span(from.coerceAtLeast(fromMs), to.coerceAtMost(toMs)) }.filter { it.toMs - it.fromMs >= SHORTEST_CUT_MS }
}

/** The parts of a take that play, once [Take.cuts] are removed. */
val Take.pieces: List<Span> get() {
    val end = startMs + keptMs
    if (!cut || cuts.isEmpty()) return listOf(Span(startMs, end))
    val pieces = mutableListOf<Span>()
    var at = startMs
    cuts.sortedBy { it.fromMs }.forEach { gap ->
        if (gap.toMs <= at || gap.fromMs >= end) return@forEach
        if (gap.fromMs > at) pieces += Span(at, gap.fromMs)
        at = maxOf(at, gap.toMs)
    }
    if (at < end) pieces += Span(at, end)
    // Too short to be seen: a flash would look like a mistake.
    return pieces.filter { it.toMs - it.fromMs >= 100 }.ifEmpty { listOf(Span(startMs, end)) }
}

/** What is read from the file. */
val Take.sourceMs: Long get() = pieces.sumOf { it.toMs - it.fromMs }

/** The picture that stands still, when it is in a part that plays. */
val Take.heldMs: Long get() = hold?.takeIf { held -> kind != TakeKind.PICTURE && pieces.any { held.atMs in it.fromMs..it.toMs } }?.ms ?: 0

/** The time it takes on screen. */
val Take.playedMs: Long get() = if (kind == TakeKind.PICTURE) keptMs else sourceMs * 100 / speed + heldMs

/** How long a sentence takes to say, at an easy pace. */
fun sayingMs(text: String): Long = text.split(Regex("\\s+")).count { word -> word.any { it.isLetterOrDigit() } } * 1_000L * 10 / 25
