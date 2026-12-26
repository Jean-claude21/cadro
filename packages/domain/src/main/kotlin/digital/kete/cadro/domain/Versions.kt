package digital.kete.cadro.domain

/** One way to assemble a project: with one start and one end among several. */
data class Version(val start: Section?, val end: Section?, val project: Project) {
    val id: String get() = "${start?.id.orEmpty()}/${end?.id.orEmpty()}"
}

fun Project.of(part: Part): List<Section> = sections.filter { it.part == part }

/** Whether the project comes out in more than one way. */
val Project.varies: Boolean get() = of(Part.START).size > 1 || of(Part.END).size > 1

/**
 * Every start with every end. Each version is an ordinary project: what plays and exports a project
 * needs to know nothing about versions. [without] are the starts and ends set aside.
 */
fun Project.versions(without: Set<String> = emptySet()): List<Version> {
    fun choices(part: Part): List<Section?> = of(part).let { all -> if (all.isEmpty()) listOf(null) else all.filter { it.id !in without && it.take != null } }
    val core = of(Part.CORE)
    return choices(Part.START).flatMap { start ->
        choices(Part.END).map { end -> Version(start, end, copy(sections = listOfNotNull(start) + core + listOfNotNull(end))) }
    }
}

/** What is watched and shown when nothing was chosen: the first version, or simply the project. */
fun Project.version(id: String? = null): Project {
    if (sections.none { it.part != Part.CORE }) return this
    versions().let { all -> all.firstOrNull { it.id == id } ?: all.firstOrNull() }?.let { return it.project }
    // Nothing complete yet: one of each, filled or not.
    fun one(part: Part) = of(part).let { all -> all.firstOrNull { it.take != null } ?: all.firstOrNull() }
    return copy(sections = listOfNotNull(one(Part.START)) + of(Part.CORE) + listOfNotNull(one(Part.END)))
}
