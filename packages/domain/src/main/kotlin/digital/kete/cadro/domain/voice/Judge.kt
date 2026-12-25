package digital.kete.cadro.domain.voice

data class Word(val text: String, val confidence: Double, val start: Double, val end: Double)

/** One decision: [command] is null when something was heard but not understood. */
data class Heard(val command: Command?, val text: String)

/**
 * Decides whether words are an order. The rules come from the voice trial: an order follows a pause, is
 * complete, and every word is heard clearly. In doubt, nothing happens.
 */
class Judge(private val phrases: Phrases) {
    private var cut: Pair<List<Word>, Double>? = null

    /** Seconds without change before a sentence is taken as finished. "film" alone waits longer: a number may follow. */
    fun patience(text: String): Double? {
        val command = match(text.split(" ").filter { it.isNotEmpty() }.map { Word(it, 1.0, 0.0, 0.0) }, minPause = 0.0) ?: return null
        return if (command.seconds != null) 0.3 else if (command.order == Order.FILM) 0.7 else 0.4
    }

    fun judge(words: List<Word>, now: Double): Heard? {
        if (words.isEmpty()) return null
        val before = cut?.takeIf { now - it.second <= JOIN }?.first.orEmpty()
        val command = match(words) ?: if (before.isEmpty()) null else match(before + words)
        // A slow sentence can be cut in two: keep its beginning for the next result.
        val kept = if (words.last().text == UNKNOWN) words.dropLast(1) else words
        cut = if (command == null && kept.any { it.text == phrases.film }) kept to now else null
        return Heard(command, words.joinToString(" ") { it.text })
    }

    private fun match(words: List<Word>, minPause: Double = MIN_PAUSE): Command? {
        val at = words.indexOfLast { it.text == phrases.film }
        if (at >= 0) {
            val sentence = words.subList(at, words.size)
            val command = phrases.parse(sentence.joinToString(" ") { it.text })
            val detached = at == 0 || words[at - 1].text == phrases.film || words[at].start - words[at - 1].end >= minPause
            if (command?.seconds != null && detached && sentence.all { it.confidence >= CLEAR }) return command
        }
        return phrases.all[words.joinToString(" ") { it.text }]?.takeIf { it.seconds == null && words.all { word -> word.confidence >= CLEAR_ALONE } }
    }

    companion object {
        const val UNKNOWN = "[unk]"
        private const val CLEAR = 0.7
        private const val CLEAR_ALONE = 0.9
        private const val MIN_PAUSE = 0.15
        private const val JOIN = 2.0
    }
}
