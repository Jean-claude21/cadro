package digital.kete.cadro.domain

import kotlinx.serialization.Serializable

/** Several videos made from the same template, one after the other. Each one stays an ordinary video. */
@Serializable
data class Series(val id: String = newId(), val name: String)

/** What was understood of a list: the [names] to make, how many were [repeated], how many are [beyond] what one series holds. */
data class Names(val names: List<String>, val repeated: Int = 0, val beyond: Int = 0)

const val MOST_IN_SERIES = 30
private val slot = Regex("""\[\s*(?:nom|name)\s*]""", RegexOption.IGNORE_CASE)

/** One name per line. Bullets and numbers are left out; the same name twice makes one video. */
fun namesIn(text: String): Names {
    val all = text.lines().map { it.replace(bullet, "").trim().take(80) }.filter { it.isNotEmpty() }
    val once = all.distinctBy { it.lowercase() }
    return Names(once.take(MOST_IN_SERIES), all.size - once.size, (once.size - MOST_IN_SERIES).coerceAtLeast(0))
}

/** This video for [name]: "[name]" in what is shown, said or advised becomes it. */
fun Project.named(name: String): Project {
    fun String.filled() = slot.replace(this) { name }
    return copy(title = name, sections = sections.map { it.copy(name = it.name.filled(), text = it.text.filled(), script = it.script.filled(), tip = it.tip.filled()) })
}

/** One video per name, in order. [start] gives a new empty video each time. */
inline fun seriesOf(names: List<String>, name: String, now: Long, start: () -> Project): List<Project> {
    val series = Series(name = name)
    return names.mapIndexed { i, each -> start().named(each).copy(series = series, createdAt = now + i, updatedAt = now + i) }
}

/** What the home shows: a video alone, or a whole series on one line. */
sealed interface Entry {
    val id: String
    data class One(val project: Project) : Entry { override val id get() = project.id }
    data class Many(val series: Series, val projects: List<Project>) : Entry {
        override val id get() = series.id
        val done get() = projects.count { it.isComplete }
        /** Complete and never exported; when all were, all of them again. */
        val toExport get() = projects.filter { it.isComplete && it.export == null }.ifEmpty { projects.filter { it.isComplete } }
    }
}

/** Keeps the order: a series stands where its latest video was. */
fun entries(projects: List<Project>): List<Entry> {
    val together = projects.filter { it.series != null }.groupBy { it.series!!.id }
    return projects.distinctBy { it.series?.id ?: it.id }.map { one -> one.series?.let { Entry.Many(it, together.getValue(it.id).sortedBy { each -> each.createdAt }) } ?: Entry.One(one) }
}
