package digital.kete.cadro.domain

/** What deserves a look about a text. Nothing here ever blocks. */
enum class TextIssue { TO_COMPLETE, TOO_LONG }

/** About 13 characters are read per second. */
private const val READ_PER_SECOND = 13

val Section.textLimit: Int get() = ((lengthMs / 1000.0) * READ_PER_SECOND).toInt()

val Section.textIssue: TextIssue? get() = when {
    text.contains('…') -> TextIssue.TO_COMPLETE
    text.length > textLimit -> TextIssue.TOO_LONG
    else -> null
}

/** A text still to complete is never shown on the video. */
val Section.shownText: String get() = if (textIssue == TextIssue.TO_COMPLETE) "" else text.trim()
