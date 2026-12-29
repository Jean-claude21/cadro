package digital.kete.cadro.domain

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** The words that go with a video where it is published. */
@Serializable
data class Post(val title: String = "", val description: String = "") {
    val isBlank get() = title.isBlank() && description.isBlank()
}

/** What somebody else just did to a video, until the person has seen it. [lost]: sections that were not there any more. */
@Serializable
data class News(val author: String, val made: Boolean = false, val lost: Int = 0)

/** All that leaves the phone about a video: words and times. Nothing here can hold a picture, a sound or the name of a file. */
@Serializable
data class Sheet(
    val id: String,
    val title: String,
    val format: Format = Format.VERTICAL,
    val brand: String? = null,
    val sections: List<Row> = emptyList(),
    val request: Request? = null,
    val corrections: List<Correction> = emptyList(),
    val post: Post? = null,
    val transition: Transition? = null,
    val series: Series? = null,
) {
    @Serializable
    data class Row(
        val id: String, val name: String, val seconds: Double, val tip: String = "", val script: String = "",
        val text: String = "", val place: String = "", val part: Part = Part.CORE, val filmed: Boolean = false,
        /** Only when the passage to this section has its own. */
        val transition: Transition? = null,
    )

    @Serializable
    data class Request(val text: String, val minSeconds: Int? = null, val maxSeconds: Int? = null, val say: List<String> = emptyList(), val avoid: List<String> = emptyList(), val tags: List<String> = emptyList())

    @Serializable
    data class Correction(val text: String, val done: Boolean)

    fun write(): String = wire.encodeToString(this)

    companion object {
        /** Absent rather than null: the server reads it so. */
        val wire = Json { ignoreUnknownKeys = true; encodeDefaults = true; explicitNulls = false; coerceInputValues = true }
    }
}

/** The sheet of a video. Longer words than the server takes are cut there, never on the phone. */
fun Project.sheet(brand: String?): Sheet = Sheet(
    id, title.take(200), format, brand?.take(200),
    sections.take(200).map { Sheet.Row(it.id, it.name.take(200), (it.lengthMs / 1_000.0).coerceIn(0.0, 600.0), it.tip.take(2_000), it.script.take(2_000), it.text.take(1_000), it.place.take(200), it.part, it.take != null, it.arrival?.kind) },
    brief?.run { Sheet.Request(text.take(20_000), minSeconds, maxSeconds, say.take(50).map { it.take(1_000) }, avoid.take(50).map { it.take(1_000) }, tags.take(50).map { it.take(200) }) },
    asks.take(200).map { Sheet.Correction(it.text.take(1_000), it.done) },
    post?.run { Post(title.take(200), description.take(5_000)) },
    transition, series?.run { copy(name = name.take(80)) },
)

/** Something an assistant asked for, waiting for the phone. */
@Serializable
data class Received(
    val id: Long,
    val video: String? = null,
    val author: String = "",
    val kind: String,
    val sheet: Sheet? = null,
    val title: String? = null,
    val sections: List<Words> = emptyList(),
    val add: List<Added> = emptyList(),
    val post: Post? = null,
    val text: String? = null,
    val transition: Transition? = null,
    val format: Format? = null,
    /** The name of a brand of this phone. */
    val brand: String? = null,
) {
    /** Only what changes in a section. */
    @Serializable
    data class Words(val id: String, val name: String? = null, val seconds: Double? = null, val tip: String? = null, val script: String? = null, val text: String? = null, val place: String? = null, val part: Part? = null, val transition: Transition? = null)

    @Serializable
    data class Added(val after: String? = null, val section: Sheet.Row)

    companion object { const val CREATE = "create"; const val CHANGE = "change"; const val POST = "post"; const val IDEA = "idea"; const val LOOK = "look" }
}

private fun planned(seconds: Double) = (seconds * SECOND).toLong().coerceIn(SECOND, MAX_SECTION_MS)
private fun Sheet.Row.section() = Section(id, name.trim().take(60), planned(seconds), tip.take(600), text = text.take(160), script = script.take(600), place = place.take(40), part = part)

/** A video prepared elsewhere, ready to film. Null when it holds nothing. */
fun Received.video(now: Long): Project? {
    val from = sheet?.takeIf { kind == Received.CREATE && it.id.isNotBlank() } ?: return null
    val rows = from.sections.filter { it.name.isNotBlank() && it.id.isNotBlank() }.distinctBy { it.id }.take(60)
    if (rows.isEmpty() || from.title.isBlank()) return null
    return Project(from.id, from.title.trim().take(80), now, sections = rows.map { it.section() }.sortedBy { it.part }, format = from.format, series = from.series?.let { it.copy(name = it.name.trim().take(80)) }, post = from.post, news = News(author, made = true))
}

/**
 * What received changes become, all together: ordinary edits, undone in one gesture. They never remove anything,
 * never touch a take, and a section that is gone is counted instead of being put back.
 */
fun Project.answer(changes: List<Received>, brands: List<Brand> = emptyList()): List<Edit> {
    var now = this
    var lost = 0
    val edits = mutableListOf<Edit>()
    fun act(edit: Edit) { edits += edit; now = now.apply(edit) }
    changes.forEach { change ->
        if (change.kind == Received.POST) change.post?.let { act(Edit.SetPost(Post(it.title.take(200), it.description.take(5_000)))) }
        if (change.kind == Received.LOOK) {
            change.brand?.let { name -> brands.firstOrNull { it.name.equals(name, ignoreCase = true) }.let { if (it == null) lost++ else act(Edit.SetBrand(it)) } }
            change.format?.let { act(Edit.SetFormat(it)) }
            change.transition?.let { act(Edit.SetPassage(Passage(it, now.pace))) }
            change.sections.forEach { words ->
                if (now.section(words.id) == null) lost++ else words.transition?.let { act(Edit.SetPassage(Passage(it, now.pace), words.id)) }
            }
        }
        if (change.kind != Received.CHANGE) return@forEach
        change.title?.takeIf { it.isNotBlank() }?.let { act(Edit.Rename(it.trim().take(80))) }
        change.sections.forEach { words ->
            val id = words.id
            if (now.section(id) == null) { lost++; return@forEach }
            words.name?.takeIf { it.isNotBlank() }?.let { act(Edit.NameSection(id, it.trim().take(60))) }
            // What is filmed keeps its real length.
            words.seconds?.let { if (now.section(id)!!.take == null) act(Edit.PlanSection(id, planned(it))) }
            words.tip?.let { act(Edit.SetTip(id, it.take(600))) }
            words.script?.let { act(Edit.SetScript(id, it.take(600))) }
            words.text?.let { act(Edit.SetText(id, it.take(160))) }
            words.place?.let { act(Edit.SetPlace(id, it.take(40))) }
            words.part?.let { act(Edit.SetPart(id, it)) }
        }
        change.add.forEach { (after, row) ->
            if (row.name.isBlank() || row.id.isBlank() || now.section(row.id) != null) return@forEach
            act(Edit.AddSection(row.section(), now.sections.indexOfFirst { it.id == after }.takeIf { it >= 0 }?.plus(1)))
        }
    }
    if (edits.isEmpty() && lost == 0) return emptyList()
    return edits + Edit.Announce(News(changes.last().author, lost = lost))
}
