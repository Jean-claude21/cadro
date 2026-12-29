package digital.kete.cadro.domain

import kotlinx.serialization.Serializable
import java.util.UUID

const val SECOND = 1_000L
const val MAX_SECTION_MS = 60 * SECOND

fun newId(): String = UUID.randomUUID().toString()

/** A video being made: what is seen (sections), what is heard on top (sounds) and how texts look. */
@Serializable
data class Project(
    val id: String = newId(),
    val title: String,
    val createdAt: Long,
    val updatedAt: Long = createdAt,
    val sections: List<Section> = emptyList(),
    val sounds: List<Sound> = emptyList(),
    val textStyle: TextStyle = TextStyle.BAND,
    val showTexts: Boolean = true,
    /** Lowers the recorded sound while the narration speaks. */
    val lowerUnderVoice: Boolean = true,
    val showCaptions: Boolean = true,
    val captionMotion: CaptionMotion = CaptionMotion.LINE,
    val format: Format = Format.VERTICAL,
    val transition: Transition = Transition.CUT,
    val pace: Pace = Pace(),
    val brandId: String? = null,
    val dress: Dress = Dress(),
    /** Changes the client asked for. */
    val asks: List<Ask> = emptyList(),
    /** Everything that was ever exported, latest first. */
    val history: List<Export> = emptyList(),
    /** What a client asked for, when the video comes from a request. */
    val brief: Brief? = null,
    /** Title and description, ready to be copied where the video is published. */
    val post: Post? = null,
    val cover: Cover? = null,
    val news: News? = null,
    /** The videos prepared together with this one. */
    val series: Series? = null,
    val export: Export? = null,
    /** The other versions that came out at the same time. */
    val exports: List<Export> = emptyList(),
) {
    val filled: List<Section> get() = sections.filter { it.take != null }
    val isComplete: Boolean get() = sections.isNotEmpty() && sections.all { it.take != null }
    val filledMs: Long get() = filled.sumOf { it.lengthMs }
    val totalMs: Long get() = sections.sumOf { it.lengthMs }

    fun section(id: String): Section? = sections.find { it.id == id }
    fun sound(role: SoundRole): Sound? = sounds.find { it.role == role }

    /** The next section to fill, keeping "film last" sections for the end. */
    fun nextToFill(after: String? = null): Section? {
        val empty = sections.filter { it.take == null }
        val from = sections.indexOfFirst { it.id == after }
        return empty.firstOrNull { !it.filmLast && sections.indexOf(it) > from } ?: empty.firstOrNull { !it.filmLast } ?: empty.firstOrNull()
    }
}

/** A place in the video. It stays when its content changes. */
@Serializable
data class Section(
    val id: String = newId(),
    val name: String,
    val plannedMs: Long = 5 * SECOND,
    /** Advice for the person filming, never shown on the video. */
    val tip: String = "",
    val filmLast: Boolean = false,
    /** A template can say that a picture is enough here. */
    val pictureFits: Boolean = false,
    val text: String = "",
    val textPosition: TextPosition = TextPosition.BOTTOM,
    /** Null follows the project style. */
    val textStyle: TextStyle? = null,
    val muted: Boolean = false,
    /** What the person says, for the prompter. Never shown on the video. */
    val script: String = "",
    /** Several starts and ends make several versions of the video. */
    val part: Part = Part.CORE,
    /** Where it is filmed, to group what shares a set. */
    val place: String = "",
    /** The transition before this section, when it is not the one of the whole video. */
    val arrival: Passage? = null,
    /** How long its sound is already heard under the section before, and still heard under the next one. */
    val soundBeforeMs: Long = 0,
    val soundAfterMs: Long = 0,
    /** Every take is kept until the person erases old ones; one is chosen. */
    val takes: List<Take> = emptyList(),
    val takeId: String? = null,
) {
    val take: Take? get() = takes.find { it.id == takeId }
    val lengthMs: Long get() = take?.playedMs ?: plannedMs
    val overMs: Long get() = take?.takeIf { it.kind == TakeKind.FILMED }?.let { (it.playedMs - plannedMs).coerceAtLeast(0) } ?: 0

    /** The longest this section can be: a picture can last, a video cannot exceed what was filmed. */
    val maxMs: Long get() = take?.takeIf { it.kind != TakeKind.PICTURE }?.let { ((it.lengthMs - it.startMs) * 100 / it.speed + it.heldMs).coerceAtMost(MAX_SECTION_MS) } ?: MAX_SECTION_MS
}

@Serializable
enum class Part { START, CORE, END }

@Serializable
enum class TakeKind { FILMED, IMPORTED, PICTURE }

/** What fills a section. Trimming never touches the file: only [startMs] and [keptMs] change. */
@Serializable
data class Take(
    val id: String = newId(),
    val kind: TakeKind,
    val file: String,
    /** Length of the file, 0 for a picture. */
    val lengthMs: Long,
    val startMs: Long = 0,
    val keptMs: Long,
    val hasSound: Boolean = kind != TakeKind.PICTURE,
    val framing: Framing = Framing(),
    /** A picture moves slightly so that it does not look frozen. */
    val drift: Boolean = kind == TakeKind.PICTURE,
    /** Moments of the file to silence: the spoken "keep going", the end signal. */
    val silences: List<Span> = emptyList(),
    val silenced: Boolean = true,
    /** What is said, once it was listened to. Null before. */
    val captions: List<Caption>? = null,
    /** Moments of the file that can be skipped, and whether they are. */
    val cuts: List<Span> = emptyList(),
    val cut: Boolean = false,
    val scene: Scene? = null,
    /** How fast it plays, in percent. The voice keeps its pitch. */
    val speed: Int = 100,
    val hold: Hold? = null,
) {
    /** The file that is seen and heard. */
    val shownFile: String get() = scene?.file ?: file
}

/** A picture taken from the video at [atMs] in its file, kept on screen for [ms]. */
@Serializable
data class Hold(val file: String, val atMs: Long, val ms: Long)

/** The picture that stands for the video where it is published: the one at [atMs], with a title or not. */
@Serializable
data class Cover(val atMs: Long = 0, val text: String = "", val position: TextPosition = TextPosition.BOTTOM)

/** A moment inside a file or a video. */
@Serializable
data class Span(val fromMs: Long, val toMs: Long)

/** [zoom] 1 fills the frame; [x] and [y] go from -1 to 1 within what overflows. */
@Serializable
data class Framing(val zoom: Float = 1f, val x: Float = 0f, val y: Float = 0f) {
    fun safe() = Framing(zoom.coerceIn(1f, 3f), x.coerceIn(-1f, 1f), y.coerceIn(-1f, 1f))
}

@Serializable
enum class TextPosition { TOP, BOTTOM }

@Serializable
enum class TextStyle { BAND, CLEAN, LABEL, LARGE }

@Serializable
enum class SoundRole { VOICE, MUSIC }

/** Something heard on top of the sections. */
@Serializable
data class Sound(
    val id: String = newId(),
    val role: SoundRole,
    val file: String,
    val name: String = "",
    val lengthMs: Long,
    /** Where it starts in the video. */
    val atMs: Long = 0,
    /** Where it starts in its own file. */
    val fromMs: Long = 0,
    val volume: Int = 100,
    val lowerUnderVoice: Boolean = false,
    val fadeOut: Boolean = false,
    /** For a narration: when somebody speaks, in file time. */
    val speech: List<Span> = emptyList(),
    val captions: List<Caption>? = null,
)

@Serializable
data class Export(val uri: String, val at: Long, val lengthMs: Long, val withTexts: Boolean, val name: String = "", val delivery: Int = 0)
