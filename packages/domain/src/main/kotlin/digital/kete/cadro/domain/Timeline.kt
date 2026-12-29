package digital.kete.cadro.domain

/** One picture or video as it is seen: when, for how long, with which text. */
data class Shot(
    val section: Section,
    val take: Take,
    val atMs: Long,
    val text: String,
    val style: TextStyle,
    /** What is said, in milliseconds since the start of the shot. */
    val captions: List<Caption> = emptyList(),
    /** What is seen as it arrives and as it leaves. Inside a section, pieces simply follow each other. */
    val arrives: Passage = Passage(),
    val leaves: Passage = Passage(),
) {
    val lengthMs: Long get() = if (take.kind == TakeKind.PICTURE) take.keptMs else take.keptMs * 100 / take.speed
    val endMs: Long get() = atMs + lengthMs
    val audible: Boolean get() = take.hasSound && !section.muted

    /** Silences in video time. */
    val silences: List<Span> get() = if (!take.silenced) emptyList() else take.silences.mapNotNull {
        val from = maxOf(it.fromMs, take.startMs)
        val to = minOf(it.toMs, take.startMs + take.keptMs)
        if (to > from) Span((from - take.startMs) * 100 / take.speed + atMs, (to - take.startMs) * 100 / take.speed + atMs) else null
    }
}

/** A sound on top, cut to the length of the video. */
data class Layer(val sound: Sound, val atMs: Long, val lengthMs: Long, val speed: Int = 100)

/**
 * The exact sequence that is played and exported. Playback and export both read this list, so what is
 * seen in the app is what comes out.
 */
data class Timeline(val shots: List<Shot>, val layers: List<Layer>, val speech: List<Span>, val lowerFilmed: Boolean, val format: Format = Format.VERTICAL, val dress: Dress = Dress(), val captionMotion: CaptionMotion = CaptionMotion.LINE) {
    val lengthMs: Long get() = shots.lastOrNull()?.endMs ?: 0

    /** Where captions go in a shot: never on its text. */
    fun captionPlace(shot: Shot): TextPosition = if (shot.text.isNotEmpty() && shot.section.textPosition == TextPosition.BOTTOM) TextPosition.TOP else TextPosition.BOTTOM

    fun shotAt(ms: Long): Shot? = shots.lastOrNull { it.atMs <= ms }

    /** Loudness of the recorded sound at a moment, 0 to 1. */
    fun filmedGain(ms: Long): Float {
        val shot = shotAt(ms) ?: return 0f
        if (!shot.audible || shot.silences.any { ms in it.fromMs until it.toMs }) return 0f
        return if (lowerFilmed) underVoice(ms) else 1f
    }

    /** Loudness of a layer at a moment, 0 to 1. */
    fun layerGain(layer: Layer, ms: Long): Float {
        val end = layer.atMs + layer.lengthMs
        if (ms < layer.atMs || ms >= end) return 0f
        var gain = layer.sound.volume / 100f
        if (layer.sound.lowerUnderVoice) gain *= underVoice(ms)
        if (layer.sound.fadeOut) gain *= ((end - ms) / FADE_MS.toFloat()).coerceIn(0f, 1f)
        return gain
    }

    /** 1 when nobody speaks, [LOW] while somebody does, with a short slope between the two. */
    private fun underVoice(ms: Long): Float {
        val away = speech.minOfOrNull { if (ms < it.fromMs) it.fromMs - ms else if (ms > it.toMs) ms - it.toMs else 0L } ?: return 1f
        return LOW + (1f - LOW) * (away / SLOPE_MS.toFloat()).coerceIn(0f, 1f)
    }

    companion object {
        const val LOW = 0.2f
        const val SLOPE_MS = 250L
        const val FADE_MS = 1_500L

        fun of(project: Project, withTexts: Boolean = project.showTexts): Timeline {
            var at = 0L
            val filmed = project.sections.flatMap { section ->
                val take = section.take ?: return@flatMap emptyList()
                // Each piece left by a cut is a shot like any other.
                val pieces = if (take.kind == TakeKind.PICTURE) listOf(take) else take.parts()
                pieces.map { part ->
                    val said = if (section.muted || part.kind == TakeKind.PICTURE) emptyList() else take.captions.orEmpty().within(part.startMs, part.startMs + part.keptMs).map { line -> line.timed { it * 100 / take.speed } }
                    Shot(section, part, at, if (withTexts) section.shownText else "", section.textStyle ?: project.textStyle, said).also { at = it.endMs }
                }
            }
            val layers = project.sounds.mapNotNull { sound ->
                val length = minOf(sound.lengthMs - sound.fromMs, at - sound.atMs)
                if (length > 0) Layer(sound, sound.atMs, length) else null
            }
            val spilled = project.sections.flatMap { section -> filmed.filter { it.section.id == section.id }.let { shots -> if (shots.isEmpty()) emptyList() else section.spills(shots.first(), shots.last(), at, project.lowerUnderVoice) } }
            val voice = layers.find { it.sound.role == SoundRole.VOICE && it.sound.volume > 0 }
            // A story told afterwards replaces what was said while filming.
            val told = voice?.sound?.captions
            val dressed = filmed.mapIndexed { i, shot ->
                fun between(before: Shot?, after: Shot?) = if (before == null || after == null || before.section.id == after.section.id) Passage() else project.passageTo(after.section)
                shot.copy(arrives = between(filmed.getOrNull(i - 1), shot), leaves = between(shot, filmed.getOrNull(i + 1)))
            }
            val shots = dressed.map { shot ->
                if (!withTexts || !project.showCaptions) shot.copy(captions = emptyList())
                else if (told == null) shot
                else (shot.atMs - voice.atMs + voice.sound.fromMs).let { from -> shot.copy(captions = told.within(from, from + shot.lengthMs)) }
            }
            val speech = voice?.sound?.speech.orEmpty().map { Span(it.fromMs - voice!!.sound.fromMs + voice.atMs, it.toMs - voice.sound.fromMs + voice.atMs) }
            return Timeline(shots, layers + spilled, speech, project.lowerUnderVoice, project.format, project.dress, captionMotion = project.captionMotion)
        }
    }
}

/** The lines heard between two moments, from the first one. A line without words left is not shown. */
private fun List<Caption>.within(from: Long, to: Long) = filter { it.toMs > from && it.fromMs < to && it.text.isNotBlank() }
    .map { line -> line.copy(fromMs = (line.fromMs - from).coerceAtLeast(0), toMs = minOf(line.toMs, to) - from, words = line.words.map { it - from }) }

/** Finds when somebody speaks from loudness levels (0 to 1), one every [stepMs]. */
fun speechSpans(levels: List<Float>, stepMs: Long, threshold: Float = 0.04f, joinMs: Long = 600): List<Span> {
    val spans = mutableListOf<Span>()
    levels.forEachIndexed { i, level ->
        if (level < threshold) return@forEachIndexed
        val from = i * stepMs
        val last = spans.lastOrNull()
        if (last != null && from - last.toMs <= joinMs) spans[spans.size - 1] = last.copy(toMs = from + stepMs) else spans += Span(from, from + stepMs)
    }
    return spans.filter { it.toMs - it.fromMs >= 150 }
}

/** What plays one after the other: the parts left by the cuts, and the picture that stands still where it was asked. */
private fun Take.parts(): List<Take> {
    fun part(from: Long, to: Long) = copy(startMs = from, keptMs = to - from, hold = null)
    val held = hold?.takeIf { heldMs > 0 } ?: return pieces.map { part(it.fromMs, it.toMs) }
    val still = Take(id = "$id.hold", kind = TakeKind.PICTURE, file = held.file, lengthMs = 0, keptMs = held.ms, framing = framing, drift = false)
    var placed = false
    return pieces.flatMap { piece ->
        if (placed || held.atMs !in piece.fromMs..piece.toMs) return@flatMap listOf(part(piece.fromMs, piece.toMs))
        placed = true
        // Less than a few pictures would only be a flash.
        listOfNotNull(part(piece.fromMs, held.atMs).takeIf { it.keptMs >= 100 }, still, part(held.atMs, piece.toMs).takeIf { it.keptMs >= 100 })
    }
}

/** How much more sound the file holds before and after what is shown, in time heard. */
val Take.soundRoom: Pair<Long, Long> get() = if (!hasSound || kind == TakeKind.PICTURE) 0L to 0L
    else minOf(MOST_SPILL, startMs * 100 / speed) to minOf(MOST_SPILL, (lengthMs - startMs - keptMs).coerceAtLeast(0) * 100 / speed)

/** The sound of a section heard under its neighbours. Pictures do not move, and the video keeps its length. */
private fun Section.spills(first: Shot, last: Shot, endMs: Long, lower: Boolean): List<Layer> {
    val take = take ?: return emptyList()
    if (muted || !take.hasSound) return emptyList()
    val (roomBefore, roomAfter) = take.soundRoom
    val before = minOf(soundBeforeMs, roomBefore, first.atMs)
    val after = minOf(soundAfterMs, roomAfter, endMs - last.endMs)
    fun layer(name: String, from: Long, at: Long, ms: Long) = Layer(Sound(id = "$id.$name", role = SoundRole.MUSIC, file = take.shownFile, lengthMs = take.lengthMs, fromMs = from, lowerUnderVoice = lower), at, ms, take.speed)
    return listOfNotNull(
        if (before >= SHORTEST_SPILL) layer("before", take.startMs - before * take.speed / 100, first.atMs - before, before) else null,
        if (after >= SHORTEST_SPILL) layer("after", take.startMs + take.keptMs, last.endMs, after) else null,
    )
}

private const val SHORTEST_SPILL = 100L
