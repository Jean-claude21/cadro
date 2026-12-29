package digital.kete.cadro.domain

import kotlinx.serialization.Serializable

/** What somebody asked for, kept as it was written, with what could be read in it. */
@Serializable
data class Brief(
    val text: String,
    val minSeconds: Int? = null,
    val maxSeconds: Int? = null,
    /** Sentences to say or show, word for word. */
    val say: List<String> = emptyList(),
    val avoid: List<String> = emptyList(),
    val tags: List<String> = emptyList(),
)

/** A video read from a text, before it exists. */
data class Plan(val title: String, val sections: List<Section>, val brief: Brief? = null) {
    val seconds get() = (sections.sumOf { it.plannedMs } / SECOND).toInt()
    fun start(fallback: String, now: Long) = Project(title = title.ifBlank { fallback }, createdAt = now, sections = sections.sortedBy { it.part }, brief = brief)
}

/** Something to film one day, as it came to mind. */
data class Idea(val id: String = newId(), val text: String, val createdAt: Long)

/** An idea always gives a video, even three words long. */
fun Idea.plan(seconds: Int): Plan {
    val plan = readPlan(text, seconds)
    val name = text.lineSequence().first { it.isNotBlank() }.trim().short()
    return Plan(plan.title.ifEmpty { name }, plan.sections.ifEmpty { listOf(Section(name = name, plannedMs = seconds * SECOND)) })
}

/** A request says how long it may last, or what must not be there. A plan does not. */
fun looksLikeRequest(text: String): Boolean = readBrief(text).brief!!.let { it.maxSeconds != null || it.avoid.isNotEmpty() }

private const val MOST_SECTIONS = 60
internal val bullet = Regex("""^\s*(?:[-*•·▪►✅☑–—]\s+|\(?\d{1,2}\s*[.)°/]\s*|(?:plan|section|scene|scène|shot|step|étape|partie|part)\s+\d{1,2}\s*[:.\-–—)]\s*)""", RegexOption.IGNORE_CASE)
private val range = Regex("""\(?\[?\b(\d{1,2}):(\d{2})\s*(?:-|–|—|à|to|→)\s*(\d{1,2}):(\d{2})\b]?\)?""")
private val shortRange = Regex("""\(?\b(\d{1,2})\s*(?:s|sec)?\s*(?:-|–|—|à|to)\s*(\d{1,2})\s*(?:secondes?|seconds?|secs?|s)\b\.?\)?""", RegexOption.IGNORE_CASE)
private val time = Regex("""\(?\b(\d{1,2})(?:[.,]\d)?\s*(?:secondes?|seconds?|secs?|s|")(?![\p{L}])\.?\)?""", RegexOption.IGNORE_CASE)
private val label = Regex("""^\s*(conseil|astuce|tip|advice|visuel|visual|image|action|texte|text|on screen|à l['’]écran|sous-titre|dire|à dire|voix|voix off|say|script|voice|voiceover|lieu|place|décor|location|set)\s*:\s*(.+)$""", RegexOption.IGNORE_CASE)
private val quoted = Regex("""[«“"]\s*([^«»“”"]{3,200}?)\s*[»”"]""")
private val avoiding = Regex("""(?:^|\b)(ne pas|n['’]utilise pas|ne (?:dis|dites|montre|montrez|mets|mettez)|évite[zr]?|éviter|interdit|interdits|pas de|sans mention|do not|don['’]t|avoid|never|no mention|not allowed)\b""", RegexOption.IGNORE_CASE)
private val lasting = Regex("""(?:(\d{1,3})\s*(?:s|sec|secondes?|seconds?)?\s*(?:-|–|à|to|et|and)\s*)?(\d{1,3})\s*(?:secondes?|seconds?|secs?|s)\b""", RegexOption.IGNORE_CASE)
private val whole = Regex("""durée|dure |longueur|total|maximum|\bmax\b|minimum|duration|length|long\b|at most|up to|vidéo de|video of|format""", RegexOption.IGNORE_CASE)
private val steps = Regex("""(?:^|[\s,.;])(?:d['’]abord|ensuite|et puis|puis|après ça|et après|après|enfin|pour finir|à la fin|first|then|after that|and then|next|finally|at the end)(?=[\s,])[\s,]*""", RegexOption.IGNORE_CASE)

/** One line of the text, once its marks, its time and its named parts are taken apart. */
private class Row(val name: String, val tip: String, val text: String, val script: String, val seconds: Int?, val marked: Boolean)

/**
 * Reads a plan written by a person or by an assistant: a list, numbers, a table, or moments like 0:00-0:05.
 * What is not understood stays in the advice of its section. [seconds] is given to sections without a time.
 */
fun readPlan(text: String, seconds: Int = 5): Plan {
    val lines = text.lines().map { it.replace("**", "").replace("__", "").replace("`", "").trim() }.filter { it.isNotEmpty() }
    var title = ""
    val intro = mutableListOf<String>()
    val rows = mutableListOf<Section>()
    lines.forEachIndexed { i, line ->
        if (line.all { it in "|-:– —=_*" }) return@forEachIndexed
        // A table names its columns just above its dashes.
        if ('|' in line && lines.getOrNull(i + 1)?.let { next -> '|' in next && next.all { it in "|-: " } } == true) return@forEachIndexed
        val named = label.matchEntire(line.replace(bullet, ""))
        if (named != null && rows.isNotEmpty()) {
            rows[rows.lastIndex] = rows.last().with(named.groupValues[1].lowercase(), named.groupValues[2].trim())
            return@forEachIndexed
        }
        if (line.startsWith("#")) { if (title.isEmpty()) title = line.trimStart('#', ' '); return@forEachIndexed }
        val row = read(line)
        when {
            row.marked || row.seconds != null -> rows += row.section(seconds)
            rows.isEmpty() && title.isEmpty() -> title = line.trimEnd(':', ' ')
            rows.isNotEmpty() -> rows[rows.lastIndex] = rows.last().let { it.copy(tip = listOf(it.tip, line).filter(String::isNotEmpty).joinToString(" ")) }
            // A heading only announces what follows; anything else is worth keeping.
            !line.endsWith(':') -> intro += line
        }
    }
    if (rows.isNotEmpty()) return Plan(title.take(80), rows.take(MOST_SECTIONS).mapIndexed { i, it -> if (i == 0 && intro.isNotEmpty()) it.copy(tip = (intro + it.tip).filter(String::isNotEmpty).joinToString(" ")) else it })
    // Nothing looks like a list: a story, told or dictated.
    val parts = text.replace('\n', '.').split(steps).flatMap { it.split(Regex("""[.;!?]+\s+|[.;]+$""")) }.map { it.trim(' ', ',', '.', '\n') }.filter { it.length > 2 }
    return Plan("", parts.take(MOST_SECTIONS).map { Section(name = it.short(), tip = if (it.length > NAME) it else "", plannedMs = seconds * SECOND) })
}

private const val NAME = 44

private fun String.short(): String = replaceFirstChar { it.uppercase() }.let { if (it.length <= NAME) it else it.take(NAME).substringBeforeLast(' ') }

private fun read(line: String): Row {
    val marked = bullet.containsMatchIn(line) || line.count { it == '|' } >= 2
    var rest = line.replace(bullet, "")
    var seconds: Int? = null
    range.find(rest)?.let { m -> val (a, b, c, d) = m.destructured; seconds = (c.toInt() * 60 + d.toInt()) - (a.toInt() * 60 + b.toInt()); rest = rest.removeRange(m.range) }
        ?: shortRange.find(rest)?.let { m -> seconds = m.groupValues[2].toInt() - m.groupValues[1].toInt(); rest = rest.removeRange(m.range) }
        ?: time.find(rest)?.let { m -> seconds = m.groupValues[1].toInt(); rest = rest.removeRange(m.range) }
    if (line.count { it == '|' } >= 2) {
        val cells = rest.trim('|', ' ').split('|').map { it.trim() }.filterIndexed { i, cell -> cell.isNotEmpty() || i > 1 }.let { if (it.firstOrNull()?.all(Char::isDigit) == true) it.drop(1) else it }.toMutableList()
        // The column of the time is now empty.
        if (cells.size > 1 && cells[1].isEmpty()) cells.removeAt(1)
        return Row(cells.getOrElse(0) { "" }, cells.getOrElse(1) { "" }, cells.getOrElse(2) { "" }.unquoted(), cells.drop(3).joinToString(" ").unquoted(), seconds, true)
    }
    val cut = Regex("""\s*(?::|\s[-–—]\s|\s\|\s)\s*""")
    val pieces = rest.trim(' ', ':', '-', '–', '—', ',', '|').split(cut, 2).map { it.trim(' ', ':', '-', '–', '—', ',') }
    val name = pieces[0]
    val after = pieces.getOrElse(1) { "" }
    val named = label.matchEntire(rest)
    if (named != null) return Row(named.groupValues[2].trim().short(), "", "", "", seconds, marked)
    return Row(name.short(), listOf(if (name.length > NAME) name else "", after).filter { it.isNotEmpty() }.joinToString(". "), "", "", seconds, marked)
}

private fun String.unquoted() = trim().trim('"', '«', '»', '“', '”', ' ').let { if (it == "-" || it == "–" || it == "—") "" else it }

private fun Row.section(fallback: Int) = Section(name = name.ifEmpty { text.short() }, tip = tip.unquoted(), text = text, script = script, plannedMs = (seconds?.takeIf { it > 0 } ?: fallback).coerceIn(1, 60) * SECOND)

private fun Section.with(label: String, value: String): Section = when (label) {
    "texte", "text", "on screen", "sous-titre", "à l'écran", "à l’écran" -> copy(text = value.unquoted())
    "dire", "à dire", "voix", "voix off", "say", "script", "voice", "voiceover" -> copy(script = value.unquoted())
    "lieu", "place", "décor", "location", "set" -> copy(place = value)
    else -> copy(tip = listOf(tip, value).filter { it.isNotEmpty() }.joinToString(". "))
}

/**
 * Reads what a client asks for. Rules (length, sentences, what to avoid) are kept apart from what must be
 * seen, which becomes the sections. The original text is never lost.
 */
fun readBrief(text: String): Plan {
    val say = quoted.findAll(text).map { it.groupValues[1].trim() }.filter { ' ' in it }.distinct().take(12).toList()
    val avoid = mutableListOf<String>()
    var min: Int? = null
    var max: Int? = null
    val kept = text.lines().filter { raw ->
        val line = raw.replace(bullet, "").trim()
        val limit = lasting.find(line)
        if (limit != null && whole.containsMatchIn(line) && range.find(line) == null) {
            max = limit.groupValues[2].toInt(); min = limit.groupValues[1].toIntOrNull() ?: min
            return@filter false
        }
        if (avoiding.containsMatchIn(line)) { avoid += line.trimEnd('.'); return@filter false }
        // A line that is only a sentence to say, or only tags, is not something to film.
        val left = line.replace(quoted, "").replace(Regex("""[#@][\p{L}\p{N}_.]+"""), "").trim(' ', ':', '.', ',')
        left.isNotEmpty() || line.isEmpty()
    }.joinToString("\n")
    val plan = readPlan(kept)
    val given = plan.sections.any { section -> section.plannedMs != 5 * SECOND }
    val limit = max
    val fitted = if (given || limit == null || plan.sections.isEmpty()) plan.sections
    else (limit / plan.sections.size).coerceIn(1, 60).let { each -> plan.sections.map { it.copy(plannedMs = each * SECOND) } }
    val brief = Brief(text.trim().take(8_000), min, max, say, avoid.take(20), Regex("""[#@][\p{L}\p{N}_.]+""").findAll(text).map { it.value.trimEnd('.') }.distinct().take(20).toList())
    // Sentences are said at the end unless they already have a place.
    val missing = say.filter { sentence -> fitted.none { sentence in it.tip || sentence in it.script || sentence in it.text } }
    val sections = if (missing.isEmpty() || fitted.isEmpty()) fitted else fitted.dropLast(1) + fitted.last().let { it.copy(script = (listOf(it.script) + missing).filter(String::isNotEmpty).joinToString(" ")) }
    return Plan(plan.title, sections, brief)
}
