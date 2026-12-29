package digital.kete.cadro.domain

/** The only way to change a project. Each edit is small, pure and can be undone by keeping the previous project. */
sealed interface Edit {
    data class Rename(val title: String) : Edit
    data class AddSection(val section: Section, val at: Int? = null) : Edit
    data class RemoveSection(val id: String) : Edit
    data class MoveSection(val id: String, val to: Int) : Edit
    data class DuplicateSection(val id: String, val newId: String = newId()) : Edit
    data class NameSection(val id: String, val name: String) : Edit
    data class SetTip(val id: String, val tip: String) : Edit
    data class SetPlace(val id: String, val place: String) : Edit
    /** Starts stay before the core and ends after it. */
    data class SetPart(val id: String, val part: Part) : Edit
    data class SetFilmLast(val id: String, val on: Boolean) : Edit
    data class SetLength(val id: String, val ms: Long) : Edit
    /** The planned time only: what already fills the section does not change. */
    data class PlanSection(val id: String, val ms: Long) : Edit
    data class AddTake(val id: String, val take: Take, val plannedMs: Long? = null) : Edit
    data class ChooseTake(val id: String, val takeId: String) : Edit
    /** Without [takeId], the chosen one. */
    data class RemoveTake(val id: String, val takeId: String? = null) : Edit
    data class Trim(val id: String, val startMs: Long, val keptMs: Long) : Edit
    data class Frame(val id: String, val framing: Framing) : Edit
    /** In percent. */
    data class SetSpeed(val id: String, val speed: Int) : Edit
    /** Cuts the section in two at [atMs] in its file. One after the other, both halves play what was there before. */
    data class Split(val id: String, val atMs: Long, val name: String, val newId: String = newId()) : Edit
    data class SetHold(val id: String, val hold: Hold?) : Edit
    data class Spill(val id: String, val beforeMs: Long, val afterMs: Long) : Edit
    data class SetDrift(val id: String, val on: Boolean) : Edit
    data class SetSilenced(val id: String, val on: Boolean) : Edit
    data class Mute(val id: String, val on: Boolean) : Edit
    data class SetText(val id: String, val text: String) : Edit
    data class PlaceText(val id: String, val position: TextPosition) : Edit
    /** Without [id], the whole video takes the style and the exceptions disappear. */
    data class StyleTexts(val style: TextStyle, val id: String? = null) : Edit
    data class SetFormat(val format: Format) : Edit
    /** For one [section] as it arrives, or for the whole video: then no section keeps its own. */
    data class SetPassage(val passage: Passage, val section: String? = null) : Edit
    /** Puts the video in a folder, dressed as the brand; null takes it out and leaves it as it is. */
    data class SetBrand(val brand: Brand?) : Edit
    data class SetDress(val dress: Dress) : Edit
    data class SetScene(val id: String, val takeId: String, val scene: Scene?) : Edit
    data class AddAsks(val texts: List<String>) : Edit
    data class CheckAsk(val id: String, val done: Boolean) : Edit
    data class RemoveAsk(val id: String) : Edit
    data class SetScript(val id: String, val script: String) : Edit
    /** What was heard in a take, whichever is chosen now. */
    data class PutCaptions(val id: String, val takeId: String, val captions: List<Caption>) : Edit
    data class PutVoiceCaptions(val soundId: String, val captions: List<Caption>) : Edit
    data class ShowCaptions(val on: Boolean) : Edit
    data class MoveCaptions(val motion: CaptionMotion) : Edit
    data class SetCover(val cover: Cover) : Edit
    /** Skips [cuts] in the take; with none, plays it whole again. */
    data class CutSilences(val id: String, val cuts: List<Span>) : Edit
    data class ShowTexts(val on: Boolean) : Edit
    data class PutSound(val sound: Sound) : Edit
    data class RemoveSound(val role: SoundRole) : Edit
    data class LowerUnderVoice(val on: Boolean) : Edit
    /** The first one, then the other versions made with it. */
    data class Exported(val export: Export, val others: List<Export> = emptyList()) : Edit
    data class SetPost(val post: Post?) : Edit
    /** Says what somebody else did. Any later change of the person puts it away; null does it alone. */
    data class Announce(val news: News?) : Edit
    /** Forgets the takes that are not chosen, to free space. */
    data object DropOldTakes : Edit
}

fun Project.apply(edit: Edit): Project = when (edit) {
    is Edit.Rename -> copy(title = edit.title)
    is Edit.AddSection -> copy(sections = sections.toMutableList().apply { add((edit.at ?: size).coerceIn(0, size), edit.section) }.sortedBy { it.part })
    is Edit.RemoveSection -> copy(sections = sections.filter { it.id != edit.id })
    is Edit.MoveSection -> section(edit.id)?.let { moved ->
        val rest = sections.filter { it.id != edit.id }
        copy(sections = rest.toMutableList().apply { add(edit.to.coerceIn(0, rest.size), moved) }.sortedBy { it.part })
    } ?: this
    is Edit.DuplicateSection -> section(edit.id)?.let { source ->
        val copy = source.copy(id = edit.newId, takes = emptyList(), takeId = null)
        apply(Edit.AddSection(copy, sections.indexOf(source) + 1))
    } ?: this
    is Edit.NameSection -> change(edit.id) { it.copy(name = edit.name) }
    is Edit.SetTip -> change(edit.id) { it.copy(tip = edit.tip) }
    is Edit.SetPlace -> change(edit.id) { it.copy(place = edit.place) }
    is Edit.SetPart -> change(edit.id) { it.copy(part = edit.part) }.let { it.copy(sections = it.sections.sortedBy { section -> section.part }) }
    is Edit.SetFilmLast -> change(edit.id) { it.copy(filmLast = edit.on) }
    is Edit.SetLength -> change(edit.id) { it.withLength(edit.ms) }
    is Edit.PlanSection -> change(edit.id) { it.copy(plannedMs = edit.ms.coerceIn(SECOND, MAX_SECTION_MS)) }
    is Edit.AddTake -> change(edit.id) {
        it.copy(takes = it.takes + edit.take, takeId = edit.take.id, plannedMs = edit.plannedMs ?: it.plannedMs)
    }
    is Edit.ChooseTake -> change(edit.id) { if (it.takes.any { take -> take.id == edit.takeId }) it.copy(takeId = edit.takeId) else it }
    is Edit.RemoveTake -> change(edit.id) {
        val rest = it.takes.filter { take -> take.id != (edit.takeId ?: it.takeId) }
        it.copy(takes = rest, takeId = it.takeId?.takeIf { kept -> rest.any { take -> take.id == kept } } ?: rest.lastOrNull()?.id)
    }
    is Edit.Trim -> changeTake(edit.id) {
        if (it.kind == TakeKind.PICTURE) return@changeTake it
        val kept = edit.keptMs.coerceIn(minOf(MIN_KEPT_MS, it.lengthMs), it.lengthMs)
        it.copy(keptMs = kept, startMs = edit.startMs.coerceIn(0, it.lengthMs - kept))
    }
    is Edit.Frame -> changeTake(edit.id) { it.copy(framing = edit.framing.safe()) }
    is Edit.SetSpeed -> changeTake(edit.id) { if (it.kind == TakeKind.PICTURE) it else it.copy(speed = edit.speed.coerceIn(SLOWEST, FASTEST)) }
    is Edit.Split -> split(edit)
    is Edit.SetHold -> changeTake(edit.id) { if (it.kind == TakeKind.PICTURE) it else it.copy(hold = edit.hold?.let { held -> held.copy(ms = held.ms.coerceIn(SHORTEST_HOLD, LONGEST_HOLD)) }) }
    is Edit.Spill -> change(edit.id) { it.copy(soundBeforeMs = edit.beforeMs.coerceIn(0, MOST_SPILL), soundAfterMs = edit.afterMs.coerceIn(0, MOST_SPILL)) }
    is Edit.SetDrift -> changeTake(edit.id) { it.copy(drift = edit.on) }
    is Edit.SetSilenced -> changeTake(edit.id) { it.copy(silenced = edit.on) }
    is Edit.Mute -> change(edit.id) { it.copy(muted = edit.on) }
    is Edit.SetText -> change(edit.id) { it.copy(text = edit.text) }
    is Edit.PlaceText -> change(edit.id) { it.copy(textPosition = edit.position) }
    is Edit.StyleTexts -> if (edit.id != null) change(edit.id) { it.copy(textStyle = edit.style) }
    else copy(textStyle = edit.style, sections = sections.map { it.copy(textStyle = null) })
    is Edit.SetFormat -> copy(format = edit.format)
    is Edit.SetPassage ->
        if (edit.section == null) copy(transition = edit.passage.kind, pace = edit.passage.pace, sections = sections.map { it.copy(arrival = null) })
        else copy(sections = sections.map { if (it.id == edit.section) it.copy(arrival = edit.passage.takeIf { own -> own != Passage(transition, pace) }) else it })
    is Edit.SetBrand -> edit.brand?.let { copy(brandId = it.id, dress = it.dress, textStyle = it.textStyle ?: textStyle, format = if (filled.isEmpty()) it.format else format) } ?: copy(brandId = null)
    is Edit.SetDress -> copy(dress = edit.dress)
    is Edit.SetScene -> change(edit.id) { section -> section.copy(takes = section.takes.map { if (it.id == edit.takeId) it.copy(scene = edit.scene, hold = null) else it }) }
    is Edit.AddAsks -> copy(asks = asks + edit.texts.map { it.trim() }.filter { it.isNotEmpty() }.map { Ask(text = it.take(400)) })
    is Edit.CheckAsk -> copy(asks = asks.map { if (it.id == edit.id) it.copy(done = edit.done) else it })
    is Edit.RemoveAsk -> copy(asks = asks.filter { it.id != edit.id })
    is Edit.SetScript -> change(edit.id) { it.copy(script = edit.script) }
    is Edit.PutCaptions -> change(edit.id) { section -> section.copy(takes = section.takes.map { if (it.id == edit.takeId) it.copy(captions = edit.captions) else it }) }
    is Edit.PutVoiceCaptions -> copy(sounds = sounds.map { if (it.id == edit.soundId) it.copy(captions = edit.captions) else it })
    is Edit.ShowCaptions -> copy(showCaptions = edit.on)
    is Edit.MoveCaptions -> copy(captionMotion = edit.motion)
    is Edit.SetCover -> copy(cover = edit.cover.copy(text = edit.cover.text.take(80)))
    is Edit.CutSilences -> changeTake(edit.id) { it.copy(cuts = edit.cuts, cut = edit.cuts.isNotEmpty()) }
    is Edit.ShowTexts -> copy(showTexts = edit.on)
    is Edit.PutSound -> copy(sounds = sounds.filter { it.role != edit.sound.role } + edit.sound.copy(volume = edit.sound.volume.coerceIn(0, 100)))
    is Edit.RemoveSound -> copy(sounds = sounds.filter { it.role != edit.role })
    is Edit.LowerUnderVoice -> copy(lowerUnderVoice = edit.on)
    is Edit.Exported -> nextDelivery.let { n -> (listOf(edit.export) + edit.others).map { it.copy(delivery = n) }.let { all -> copy(export = all.first(), exports = all.drop(1), history = all + history) } }
    is Edit.SetPost -> copy(post = edit.post?.takeIf { !it.isBlank })
    is Edit.Announce -> copy(news = edit.news)
    Edit.DropOldTakes -> copy(sections = sections.map { it.copy(takes = listOfNotNull(it.take)) })
}

/** Every file a project still needs. What is not listed anywhere can be erased. */
fun Project.files(): Set<String> = (sections.flatMap { it.takes }.flatMap { listOfNotNull(it.file, it.scene?.file, it.hold?.file) } + sounds.map { it.file } + listOfNotNull(dress.logo)).toSet()

private const val MIN_KEPT_MS = 500L
const val SLOWEST = 25
const val FASTEST = 400
const val SHORTEST_HOLD = 500L
const val LONGEST_HOLD = 5 * SECOND
const val MOST_SPILL = 3 * SECOND

/** Where a take can be cut in two: each half stays long enough to be seen. */
val Take.splits: LongRange get() = if (kind == TakeKind.PICTURE) LongRange.EMPTY else startMs + MIN_KEPT_MS..startMs + keptMs - MIN_KEPT_MS

private fun Project.split(edit: Edit.Split): Project {
    val section = section(edit.id) ?: return this
    val take = section.take ?: return this
    if (edit.atMs !in take.splits) return this
    fun half(from: Long, to: Long, held: Boolean) = take.copy(startMs = from, keptMs = to - from, hold = take.hold.takeIf { held })
    val early = take.hold?.let { it.atMs < edit.atMs } ?: true
    val first = half(take.startMs, edit.atMs, early)
    val second = half(edit.atMs, take.startMs + take.keptMs, !early).copy(id = newId())
    fun planned(half: Take) = half.playedMs.coerceIn(SECOND, MAX_SECTION_MS)
    val before = section.copy(takes = section.takes.map { if (it.id == take.id) first else it }, plannedMs = planned(first), soundAfterMs = 0)
    // Nothing shows between the two, whatever the transition of the video.
    val after = section.copy(id = edit.newId, name = edit.name, takes = listOf(second), takeId = second.id, plannedMs = planned(second), soundBeforeMs = 0, arrival = Passage(), filmLast = false)
    return copy(sections = sections.flatMap { if (it.id == section.id) listOf(before, after) else listOf(it) })
}

private fun Section.withLength(ms: Long): Section {
    val wanted = ms.coerceIn(SECOND, MAX_SECTION_MS)
    val take = take ?: return copy(plannedMs = wanted)
    val kept = if (take.kind == TakeKind.PICTURE) wanted else ((wanted - take.heldMs).coerceAtLeast(MIN_KEPT_MS) * take.speed / 100 + take.keptMs - take.sourceMs).coerceAtMost(take.lengthMs - take.startMs)
    val changed = copy(takes = takes.map { if (it.id == take.id) it.copy(keptMs = kept) else it })
    return if (take.kind == TakeKind.PICTURE) changed.copy(plannedMs = kept) else changed
}

private inline fun Project.change(id: String, how: (Section) -> Section) = copy(sections = sections.map { if (it.id == id) how(it) else it })

private inline fun Project.changeTake(id: String, how: (Take) -> Take) =
    change(id) { section -> section.copy(takes = section.takes.map { if (it.id == section.takeId) how(it) else it }) }
