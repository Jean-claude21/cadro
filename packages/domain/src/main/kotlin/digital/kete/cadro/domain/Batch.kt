package digital.kete.cadro.domain

/** One thing to film during a session over several videos. */
data class Job(val project: Project, val section: Section)

enum class BatchOrder { VIDEO, PLACE }

/**
 * What is left to film in several videos. By place, sections that share a place follow each other, in the
 * order places first appear; those without a place keep the order of their videos, at the end.
 */
fun batch(projects: List<Project>, order: BatchOrder): List<Job> {
    val jobs = projects.flatMap { project ->
        val empty = project.sections.filter { it.take == null }
        (empty.filter { !it.filmLast } + empty.filter { it.filmLast }).map { Job(project, it) }
    }
    if (order == BatchOrder.VIDEO) return jobs
    val places = jobs.map { it.section.placeKey }.filter { it.isNotEmpty() }.distinct()
    return jobs.sortedBy { job -> places.indexOf(job.section.placeKey).let { if (it < 0) places.size else it } }
}

/** How many times the set has to be arranged: each change of place counts. */
fun setups(jobs: List<Job>): Int = jobs.zipWithNext().count { (a, b) -> a.section.placeKey != b.section.placeKey || a.section.placeKey.isEmpty() && a.project.id != b.project.id } + if (jobs.isEmpty()) 0 else 1

/** Two spellings of the same place are one place. */
val Section.placeKey: String get() = place.trim().lowercase()

/** Where imported files go: into the empty sections in order, then into new ones. */
fun Project.spread(takes: List<Take>, fill: Boolean = true, nameOf: (Int) -> String): List<Edit> {
    val empty = if (fill) sections.filter { it.take == null } else emptyList()
    return takes.mapIndexed { i, take ->
        val target = empty.getOrNull(i)
        if (target != null) Edit.AddTake(target.id, take.within(target.plannedMs))
        else (sections.size + i - empty.size.coerceAtMost(takes.size)).let { at -> Edit.AddSection(Section(name = nameOf(at + 1), plannedMs = take.keptMs, takes = listOf(take), takeId = take.id)) }
    }
}

/** A picture takes the planned time; a video cannot last more than it does. */
private fun Take.within(planned: Long) = copy(keptMs = if (kind == TakeKind.PICTURE) planned else minOf(planned, lengthMs))

/** Everything that was filmed or imported, the latest videos first, each file once. */
data class Found(val take: Take, val section: Section, val project: Project)

fun library(projects: List<Project>, except: String? = null): List<Found> = projects.filter { it.id != except }
    .flatMap { project -> project.sections.flatMap { section -> section.takes.map { Found(it, section, project) } } }
    .distinctBy { it.take.file to it.take.startMs }

/** The same moment in another video: its own identity, the same untouched file. */
fun Take.reused(): Take = copy(id = newId())
