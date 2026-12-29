package digital.kete.cadro.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.SpeedParameters
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.GainProcessor
import androidx.media3.common.audio.SpeedProvider
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.MatrixTransformation
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.RgbMatrix
import androidx.media3.effect.TextureOverlay
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import com.google.common.collect.ImmutableList
import digital.kete.cadro.domain.Caption
import digital.kete.cadro.domain.CaptionMotion
import digital.kete.cadro.domain.Dress
import digital.kete.cadro.domain.Format
import digital.kete.cadro.domain.Framing
import digital.kete.cadro.domain.Layer
import digital.kete.cadro.domain.Shot
import digital.kete.cadro.domain.TakeKind
import digital.kete.cadro.domain.TextPosition
import digital.kete.cadro.domain.Timeline
import digital.kete.cadro.domain.Transition
import digital.kete.cadro.domain.motion
import java.io.File
import kotlin.math.max

/** Turns a timeline into what Media3 plays and exports. Playback and export share it entirely. */
@OptIn(UnstableApi::class)
internal class Montage(context: Context, private val upright: Upright, private val stills: Stills = Stills(2)) {
    private val painter = TextPainter(context)

    fun compose(timeline: Timeline, size: Size): Composition {
        // Asking for both tracks fills pictures and silent videos with silence.
        val pictures = EditedMediaItemSequence.Builder(setOf(C.TRACK_TYPE_VIDEO, C.TRACK_TYPE_AUDIO)).apply { timeline.shots.forEachIndexed { i, shot -> addItem(item(timeline, shot, timeline.shots.getOrNull(i - 1), size)) } }.build()
        val sounds = lanes(timeline.layers).map { lane ->
            EditedMediaItemSequence.Builder(setOf(C.TRACK_TYPE_AUDIO)).apply {
                var at = 0L
                lane.forEach { layer ->
                    if (layer.atMs > at) addGap((layer.atMs - at) * 1_000)
                    addItem(item(timeline, layer))
                    at = layer.atMs + layer.lengthMs
                }
            }.build()
        }
        return Composition.Builder(listOf(pictures) + sounds).setHdrMode(Composition.HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_OPEN_GL).build()
    }

    private fun item(timeline: Timeline, shot: Shot, before: Shot?, size: Size): EditedMediaItem {
        val take = shot.take
        val picture = take.kind == TakeKind.PICTURE
        val media = MediaItem.Builder().setUri(Uri.fromFile(File(take.shownFile))).apply {
            if (picture) setImageDurationMs(shot.lengthMs)
            else setClippingConfiguration(MediaItem.ClippingConfiguration.Builder().setStartPositionMs(take.startMs).setEndPositionMs(take.startMs + take.keptMs).build())
        }.build()
        val effects = buildList<Effect> {
            add(Framed(size, take.framing, if (take.drift && picture) shot.lengthMs else 0, shot) { upright.turn(Uri.fromFile(File(take.shownFile))) })
            if (shot.arrives.kind.lights || shot.leaves.kind.lights) add(Lit(shot))
            if (before != null && shot.arrives.kind.mixes) add(Mixed(shot, before, size, stills))
            if (shot.text.isNotEmpty() || timeline.dress.logo != null) add(OverlayEffect(ImmutableList.of<TextureOverlay>(Words(shot, timeline.dress, size))))
            if (shot.captions.isNotEmpty()) add(OverlayEffect(ImmutableList.of<TextureOverlay>(Said(shot, timeline.captionPlace(shot), timeline.dress, size, timeline.captionMotion))))
        }
        return EditedMediaItem.Builder(media)
            .setDurationUs((if (picture) shot.lengthMs else take.lengthMs) * 1_000)
            .apply { if (picture) setFrameRate(FRAMES) else if (take.speed != 100) setSpeed(at(take.speed)) }
            .setRemoveAudio(!shot.audible)
            .setEffects(Effects(if (shot.audible) listOf(gain { timeline.filmedGain(shot.atMs + it) }) else emptyList(), effects))
            .build()
    }

    private fun item(timeline: Timeline, layer: Layer): EditedMediaItem {
        val sound = layer.sound
        val media = MediaItem.Builder().setUri(Uri.fromFile(File(sound.file)))
            .setClippingConfiguration(MediaItem.ClippingConfiguration.Builder().setStartPositionMs(sound.fromMs).setEndPositionMs(sound.fromMs + layer.lengthMs * layer.speed / 100).build()).build()
        return EditedMediaItem.Builder(media).setRemoveVideo(true).setDurationUs(sound.lengthMs * 1_000)
            .apply { if (layer.speed != 100) setSpeed(at(layer.speed)) }
            .setEffects(Effects(listOf(gain { timeline.layerGain(layer, layer.atMs + it) }), emptyList())).build()
    }

    /** Faster or slower, with the same pitch. */
    private fun at(percent: Int) = SpeedParameters(object : SpeedProvider {
        override fun getSpeed(timeUs: Long) = percent / 100f
        override fun getNextSpeedChangeTimeUs(timeUs: Long) = C.TIME_UNSET
    }, true)

    /** Sounds that do not overlap share a track: a phone mixes few of them at once. */
    private fun lanes(layers: List<Layer>): List<List<Layer>> = mutableListOf<MutableList<Layer>>().apply {
        layers.sortedBy { it.atMs }.forEach { layer -> (find { lane -> lane.last().let { it.atMs + it.lengthMs } <= layer.atMs } ?: mutableListOf<Layer>().also { add(it) }) += layer }
    }

    /** Loudness that changes with time, in milliseconds since the start of the item. */
    private fun gain(at: (Long) -> Float): AudioProcessor = GainProcessor(object : GainProcessor.GainProvider {
        private var block = -1L
        private var value = 1f
        override fun getGainFactorAtSamplePosition(position: Long, rate: Int): Float {
            // One value every 5 ms is smooth enough and light.
            val now = position * 200 / rate
            if (now != block) { block = now; value = at(now * 5) }
            return value
        }
        /** Unity is only promised until the next value is computed. */
        override fun isUnityUntil(position: Long, rate: Int): Long =
            if (getGainFactorAtSamplePosition(position, rate) == 1f) ((block + 1) * rate + 199) / 200 else C.TIME_UNSET
    })

    private inner class Words(private val shot: Shot, private val dress: Dress, private val size: Size) : BitmapOverlay() {
        private var picture: Bitmap? = null
        override fun getBitmap(presentationTimeUs: Long): Bitmap = picture ?: Bitmap.createBitmap(size.width, size.height, Bitmap.Config.ARGB_8888).also {
            painter.draw(Canvas(it), size.width.toFloat(), size.height.toFloat(), shot.text, shot.style, shot.section.textPosition, dress = dress)
            painter.logo(Canvas(it), size.width.toFloat(), size.height.toFloat(), dress)
            picture = it
        }
        override fun release() { super.release(); picture = null }
    }

    /** What is said, line after line. Times given by the player are those of the whole video. */
    private inner class Said(private val shot: Shot, private val place: TextPosition, private val dress: Dress, private val size: Size, private val motion: CaptionMotion) : BitmapOverlay() {
        private var picture: Bitmap? = null
        private var drawn: Pair<Caption, Int?>? = null
        private var empty: Bitmap? = null
        override fun getBitmap(presentationTimeUs: Long): Bitmap {
            val at = presentationTimeUs / 1_000 - shot.atMs
            val line = shot.captions.lastOrNull { at >= it.fromMs && at < it.toMs } ?: return empty ?: blank().also { empty = it }
            val now = line to if (motion == CaptionMotion.LINE) null else line.wordAt(at)
            if (now != drawn) { picture = blank().also { painter.draw(Canvas(it), size.width.toFloat(), size.height.toFloat(), line.text, shot.style, place, CAPTION, dress, now.second, motion) }; drawn = now }
            return picture!!
        }
        private fun blank() = Bitmap.createBitmap(size.width, size.height, Bitmap.Config.ARGB_8888)
        override fun release() { super.release(); picture = null; empty = null; drawn = null }
    }

    companion object {
        /** A little smaller than a text that was written to be seen. */
        const val CAPTION = .82f
        const val FRAMES = 30
        fun full(format: Format) = Size(format.width, format.height)
        /** Enough for a phone screen, and light for a modest one. */
        fun screen(format: Format) = Size(format.width * 2 / 3, format.height * 2 / 3)
    }
}

private val Transition.lights get() = this == Transition.FADE || this == Transition.FLASH

/** Towards black or white, at the ends of a shot. Texts are drawn after: they stay readable. */
@OptIn(UnstableApi::class)
private class Lit(private val shot: Shot) : RgbMatrix {
    override fun getMatrix(presentationTimeUs: Long, useHdr: Boolean): FloatArray {
        val light = shot.motion(presentationTimeUs / 1_000 - shot.atMs).light
        val keep = 1 - kotlin.math.abs(light)
        val add = light.coerceAtLeast(0f)
        return floatArrayOf(keep, 0f, 0f, 0f, 0f, keep, 0f, 0f, 0f, 0f, keep, 0f, add, add, add, 1f)
    }
}

/** Fills the frame, shows the chosen part, and moves slowly forward when [driftMs] is set. [turn] is what is left to turn, to the right. */
@OptIn(UnstableApi::class)
internal class Framed(private val out: Size, private val framing: Framing, private val driftMs: Long, private val shot: Shot? = null, private val turn: () -> Int = { 0 }) : MatrixTransformation {
    private var fillX = 1f
    private var fillY = 1f
    private var turned = 0
    private var first = Long.MIN_VALUE

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        turned = turn()
        val given = if (turned % 180 == 0) inputWidth / inputHeight.toFloat() else inputHeight / inputWidth.toFloat()
        val wanted = out.width / out.height.toFloat()
        fillX = max(1f, given / wanted)
        fillY = max(1f, wanted / given)
        return out
    }

    override fun getMatrix(presentationTimeUs: Long): Matrix {
        if (first == Long.MIN_VALUE || presentationTimeUs < first) first = presentationTimeUs
        val progress = if (driftMs > 0) ((presentationTimeUs - first) / 1_000f / driftMs).coerceIn(0f, 1f) else 0f
        val zoom = framing.zoom * (1f + DRIFT * progress) * (shot?.motion(presentationTimeUs / 1_000 - shot.atMs)?.zoom ?: 1f)
        val x = fillX * zoom
        val y = fillY * zoom
        return Matrix().apply { setRotate(-turned.toFloat()); postScale(x, y); postTranslate(-framing.x * (x - 1), framing.y * (y - 1)) }
    }

    companion object { const val DRIFT = .07f }
}
