package digital.kete.cadro.domain

import java.text.Normalizer

enum class Verdict { GOOD, WRONG, UNSURE }

/** One thing looked at before the video leaves. It never blocks. */
sealed interface Control {
    val verdict: Verdict
    data class Length(override val verdict: Verdict, val lengthMs: Long, val minSeconds: Int?, val maxSeconds: Int?) : Control
    /** UNSURE: nobody listened to the takes yet, so it may have been said. */
    data class Sentence(override val verdict: Verdict, val text: String) : Control
    data class Asks(override val verdict: Verdict, val left: Int) : Control
}

/** Compares a version with what was asked for. Empty when nothing was asked. */
fun Project.controls(): List<Control> = buildList {
    val brief = brief
    if (brief?.maxSeconds != null || brief?.minSeconds != null) {
        val good = filledMs <= (brief.maxSeconds ?: Int.MAX_VALUE) * SECOND + SECOND / 2 && filledMs >= (brief.minSeconds ?: 0) * SECOND - SECOND / 2
        add(Control.Length(if (good) Verdict.GOOD else Verdict.WRONG, filledMs, brief.minSeconds, brief.maxSeconds))
    }
    val shown = filled.map { it.shownText }.filter { it.isNotBlank() && showTexts }
    val voice = sound(SoundRole.VOICE)
    val speaking = filled.filter { it.take!!.hasSound && !it.muted }
    val heard = (voice?.captions ?: speaking.flatMap { it.take!!.captions.orEmpty() }).joinToString(" ") { it.text }
    val unheard = if (voice != null) voice.captions == null else speaking.any { it.take!!.captions == null }
    brief?.say.orEmpty().forEach { sentence ->
        val found = holds(shown.joinToString(" "), sentence) || holds(heard, sentence)
        add(Control.Sentence(if (found) Verdict.GOOD else if (unheard) Verdict.UNSURE else Verdict.WRONG, sentence))
    }
    if (asks.isNotEmpty()) asks.count { !it.done }.let { add(Control.Asks(if (it == 0) Verdict.GOOD else Verdict.WRONG, it)) }
}

private fun words(text: String) = Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }

/** Whether nearly all the words are there, in order and close together: listening can miss one. */
internal fun holds(text: String, sentence: String): Boolean {
    val wanted = words(sentence)
    val all = words(text)
    if (wanted.isEmpty()) return true
    val room = wanted.size + wanted.size / 4 + 1
    return all.indices.any { from -> common(all.subList(from, minOf(all.size, from + room)), wanted) >= wanted.size * .85 }
}

private fun common(a: List<String>, b: List<String>): Int {
    var line = IntArray(b.size + 1)
    a.forEach { word ->
        val next = IntArray(b.size + 1)
        b.forEachIndexed { i, other -> next[i + 1] = if (word == other) line[i] + 1 else maxOf(line[i + 1], next[i]) }
        line = next
    }
    return line.last()
}

/** Number of the next delivery: every file sent keeps its own. */
val Project.nextDelivery: Int get() = (history.maxOfOrNull { it.delivery } ?: 0) + 1

/** The name of a file that somebody else will receive. */
fun Project.fileName(brand: String?, version: String = ""): String =
    listOfNotNull(brand, title, version.takeIf { it.isNotEmpty() }, "V$nextDelivery").joinToString(" - ") { it.replace(Regex("""[\\/:*?"<>|\n]"""), " ").trim() }
