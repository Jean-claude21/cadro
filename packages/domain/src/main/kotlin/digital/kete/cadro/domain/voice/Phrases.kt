package digital.kete.cadro.domain.voice

enum class Order { FILM, NEXT, AGAIN, CONTINUE, STOP, REPEAT }

/** What the person asked for. [seconds] is set only for "film N seconds". */
data class Command(val order: Order, val seconds: Int? = null)

/** The closed list of sentences understood in one language, each with its meaning. */
class Phrases private constructor(val language: String, words: Map<Order, String>, private val number: (Int) -> String, private val unit: (Int) -> String, extra: (Int) -> String?) {
    val film: String = words.getValue(Order.FILM)
    private val said = words

    val all: Map<String, Command> = buildMap {
        words.forEach { (order, word) -> put(word, Command(order)) }
        for (n in 1..MAX_SECONDS) {
            put(film(n), Command(Order.FILM, n))
            extra(n)?.let { put("$film $it ${unit(n)}", Command(Order.FILM, n)) }
        }
    }

    fun film(seconds: Int) = "$film ${number(seconds)} ${unit(seconds)}"
    fun word(order: Order) = said.getValue(order)

    /** Accepts singular and plural: they sound the same. */
    fun parse(text: String): Command? = text.trim().let { all[it] ?: all["${it}s"] ?: all[it.removeSuffix("s")] }

    companion object {
        const val MAX_SECONDS = 60
        private val french by lazy {
            Phrases(
                "fr", mapOf(Order.FILM to "filme", Order.NEXT to "suivant", Order.AGAIN to "refais", Order.CONTINUE to "continue", Order.STOP to "stop", Order.REPEAT to "répète"),
                { if (it == 1) "une" else frenchNumber(it) }, { if (it == 1) "seconde" else "secondes" },
                // "vingt et une secondes" is as common as "vingt et un secondes".
                { if (it > 20 && it % 10 == 1) "${frenchNumber(it)}e" else null },
            )
        }
        private val english by lazy {
            Phrases(
                "en", mapOf(Order.FILM to "record", Order.NEXT to "next", Order.AGAIN to "again", Order.CONTINUE to "keep going", Order.STOP to "stop", Order.REPEAT to "repeat"),
                ::englishNumber, { if (it == 1) "second" else "seconds" }, { null },
            )
        }
        fun of(language: String) = if (language == "fr") french else english

        private val frenchUnits = "zéro un deux trois quatre cinq six sept huit neuf dix onze douze treize quatorze quinze seize".split(" ")
        private val frenchTens = listOf("", "", "vingt", "trente", "quarante", "cinquante", "soixante")
        fun frenchNumber(n: Int): String = when {
            n <= 16 -> frenchUnits[n]
            n < 20 -> "dix ${frenchUnits[n - 10]}"
            n % 10 == 0 -> frenchTens[n / 10]
            n % 10 == 1 -> "${frenchTens[n / 10]} et un"
            else -> "${frenchTens[n / 10]} ${frenchUnits[n % 10]}"
        }

        private val englishUnits = ("zero one two three four five six seven eight nine ten eleven twelve thirteen fourteen fifteen sixteen seventeen eighteen nineteen").split(" ")
        private val englishTens = listOf("", "", "twenty", "thirty", "forty", "fifty", "sixty")
        fun englishNumber(n: Int): String = when {
            n < 20 -> englishUnits[n]
            n % 10 == 0 -> englishTens[n / 10]
            else -> "${englishTens[n / 10]} ${englishUnits[n % 10]}"
        }
    }
}
