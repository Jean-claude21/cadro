package digital.kete.cadro.domain

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** A text in the languages of the app. */
@Serializable
data class Words(val fr: String = "", val en: String = "") {
    fun of(language: String) = if (language == "fr") fr else en
    companion object { fun same(text: String) = Words(text, text) }
}

/** How the videos of a template look. [brandId] and [music] belong to this phone: they never travel. */
@Serializable
data class Dressing(val transition: Transition = Transition.CUT, val format: Format = Format.VERTICAL, val tint: Int? = null, val brandId: String? = null, val music: Sound? = null, val pace: Pace = Pace(), val captionMotion: CaptionMotion = CaptionMotion.LINE) {
    /** What another phone can use. */
    fun shared() = copy(brandId = null, music = null)
}

/** A project whose sections are empty. Shipped templates and the person's own have the same shape. */
@Serializable
data class Template(val id: String, val name: Words, val steps: List<Step>, val textStyle: TextStyle = TextStyle.BAND, val mine: Boolean = false, val look: Dressing? = null) {
    val hasShort: Boolean get() = steps.any { it.shortSeconds == null }.let { some -> some && steps.any { it.shortSeconds != null } }

    fun steps(short: Boolean): List<Pair<Step, Int>> =
        if (short) steps.mapNotNull { step -> step.shortSeconds?.let { step to it } } else steps.map { it to it.seconds }

    fun seconds(short: Boolean): Int = steps(short).sumOf { it.second }

    fun start(short: Boolean, language: String, now: Long): Project = Project(
        title = name.of(language),
        createdAt = now,
        textStyle = textStyle,
        transition = look?.transition ?: Transition.CUT,
        pace = look?.pace ?: Pace(),
        captionMotion = look?.captionMotion ?: CaptionMotion.LINE,
        format = look?.format ?: Format.VERTICAL,
        dress = Dress(tint = look?.tint),
        sounds = listOfNotNull(look?.music?.copy(id = newId())),
        sections = steps(short).map { (step, seconds) ->
            Section(
                name = step.name.of(language),
                plannedMs = seconds * SECOND,
                tip = step.tip.of(language),
                text = step.text.of(language),
                textPosition = step.textPosition,
                filmLast = step.filmLast,
                pictureFits = step.pictureFits,
                script = step.script.of(language),
                place = step.place.of(language),
                part = step.part,
                arrival = step.arrival,
            )
        },
    )

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        /** The templates shipped with the app: data, never code. */
        val shipped: List<Template> by lazy {
            json.decodeFromString(Template::class.java.getResource("/templates.json")!!.readText())
        }

        /** Keeps the structure of a project, never its pictures. */
        fun from(project: Project, name: String, keepTips: Boolean, keepTexts: Boolean, keepLook: Boolean = true, id: String = newId()) = Template(
            id = id,
            name = Words.same(name),
            mine = true,
            textStyle = project.textStyle,
            look = if (keepLook) Dressing(project.transition, project.format, project.dress.tint, project.brandId, project.sounds.find { it.role == SoundRole.MUSIC }, project.pace, project.captionMotion) else null,
            steps = project.sections.map {
                Step(
                    name = Words.same(it.name),
                    tip = Words.same(if (keepTips) it.tip else ""),
                    text = Words.same(if (keepTexts) it.text else ""),
                    seconds = ((it.lengthMs + SECOND / 2) / SECOND).toInt().coerceAtLeast(1),
                    textPosition = it.textPosition,
                    filmLast = it.filmLast,
                    pictureFits = it.pictureFits || it.take?.kind == TakeKind.PICTURE,
                    script = Words.same(if (keepTexts) it.script else ""),
                    place = Words.same(it.place),
                    part = it.part,
                    arrival = if (keepLook) it.arrival else null,
                )
            },
        )
    }
}

@Serializable
data class Step(
    val name: Words,
    val tip: Words = Words(),
    val text: Words = Words(),
    val seconds: Int,
    /** Absent when the short version skips this step. */
    val shortSeconds: Int? = null,
    val textPosition: TextPosition = TextPosition.BOTTOM,
    val filmLast: Boolean = false,
    val pictureFits: Boolean = false,
    val script: Words = Words(),
    val place: Words = Words(),
    val part: Part = Part.CORE,
    /** The transition before this section, when it has its own. */
    val arrival: Passage? = null,
)
