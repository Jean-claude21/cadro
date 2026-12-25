package digital.kete.cadro.domain

/** One picture or video as it is seen: when, for how long, with which text. */
data class Shot(
    val section: Section,
    val take: Take,
    val atMs: Long,
    val text: String,
    val style: TextStyle,
) {
    val lengthMs: Long get() = take.keptMs
    val endMs: Long get() = atMs + lengthMs
    val audible: Boolean get() = take.hasSound && !section.muted

    /** Silences in video time. */
    val silences: List<Span> get() = if (!take.silenced) emptyList() else take.silences.mapNotNull {
        val from = maxOf(it.fromMs, take.startMs)
        val to = minOf(it.toMs, take.startMs + take.keptMs)
        if (to > from) Span(from - take.startMs + atMs, to - take.startMs + atMs) else null
    }
}

/** A sound on top, cut to the length of the video. */
data class Layer(val sound: Sound, val atMs: Long, val lengthMs: Long)

/**
 * The exact sequence that is played and exported. Playback and export both read this list, so what is
 * seen in the app is what comes out.
 */
data class Timeline(val shots: List<Shot>, val layers: List<Layer>, val speech: List<Span>, val lowerFilmed: Boolean) {
    val lengthMs: Long get() = shots.lastOrNull()?.endMs ?: 0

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
            val shots = project.sections.mapNotNull { section ->
                val take = section.take ?: return@mapNotNull null
                Shot(section, take, at, if (withTexts) section.shownText else "", section.textStyle ?: project.textStyle).also { at = it.endMs }
            }
            val layers = project.sounds.mapNotNull { sound ->
                val length = minOf(sound.lengthMs - sound.fromMs, at - sound.atMs)
                if (length > 0) Layer(sound, sound.atMs, length) else null
            }
            val voice = layers.find { it.sound.role == SoundRole.VOICE && it.sound.volume > 0 }
            val speech = voice?.sound?.speech.orEmpty().map { Span(it.fromMs - voice!!.sound.fromMs + voice.atMs, it.toMs - voice.sound.fromMs + voice.atMs) }
            return Timeline(shots, layers, speech, project.lowerUnderVoice)
        }
    }
}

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
