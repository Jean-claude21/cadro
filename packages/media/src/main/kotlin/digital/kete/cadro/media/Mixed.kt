package digital.kete.cadro.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.opengl.GLES20
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram
import digital.kete.cadro.domain.Direction
import digital.kete.cadro.domain.Shot
import digital.kete.cadro.domain.TakeKind
import digital.kete.cadro.domain.Transition
import digital.kete.cadro.domain.mix
import java.util.concurrent.Executors
import java.util.concurrent.Future
import kotlin.math.max

/** The last pictures of shots, as they were on screen. A few are kept: seeking back and forth needs them again. */
@OptIn(UnstableApi::class)
internal class Stills(private val most: Int) {
    private data class Key(val file: String, val atMs: Long, val framing: Any, val drift: Boolean, val size: Size)
    private val known = object : LinkedHashMap<Key, Future<Bitmap?>>(16, .75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Key, Future<Bitmap?>>) = size > most
    }

    /** Starts reading it, so that it is ready when the transition comes. */
    fun ask(shot: Shot, size: Size): Future<Bitmap?> = synchronized(known) {
        val take = shot.take
        known.getOrPut(Key(take.shownFile, take.startMs + take.keptMs, take.framing, take.drift, size)) { reader.submit<Bitmap?> { runCatching { last(shot, size) }.onFailure { Log.w("CadroMedia", "no last picture", it) }.getOrNull() } }
    }

    private fun last(shot: Shot, size: Size): Bitmap? {
        val take = shot.take
        val still = take.kind == TakeKind.PICTURE
        val source = (if (still) whole(take.shownFile, size) else Thumbs.frame(take.shownFile, (take.startMs + take.keptMs - 20).coerceAtLeast(0), minOf(size.width, size.height))) ?: return null
        // The same place in the frame as [Framed] gives it.
        val given = source.width / source.height.toFloat()
        val wanted = size.width / size.height.toFloat()
        val zoom = take.framing.zoom * if (still && take.drift) 1 + Framed.DRIFT else 1f
        val x = max(1f, given / wanted) * zoom
        val y = max(1f, wanted / given) * zoom
        val middleX = size.width / 2f * (1 - take.framing.x * (x - 1))
        val middleY = size.height / 2f * (1 - take.framing.y * (y - 1))
        return Bitmap.createBitmap(size.width, size.height, Bitmap.Config.ARGB_8888).also {
            Canvas(it).drawBitmap(source, null, RectF(middleX - size.width * x / 2, middleY - size.height * y / 2, middleX + size.width * x / 2, middleY + size.height * y / 2), Paint(Paint.FILTER_BITMAP_FLAG))
        }
    }

    private fun whole(file: String, size: Size): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file, bounds)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= size.width && bounds.outHeight / (sample * 2) >= size.height) sample *= 2
        return BitmapFactory.decodeFile(file, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    private companion object { val reader = Executors.newSingleThreadExecutor { Thread(it, "cadro-stills").apply { isDaemon = true } } }
}

/** Mixes the start of [shot] with the last picture of the one [before]. Alone on screen, a shot goes through untouched. */
@OptIn(UnstableApi::class)
internal class Mixed(private val shot: Shot, private val before: Shot, private val size: Size, private val stills: Stills) : GlEffect {
    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram = Program(useHdr)

    private inner class Program(useHdr: Boolean) : BaseGlShaderProgram(useHdr, 1) {
        private val program = try { GlProgram(VERTEX, FRAGMENT) } catch (e: GlUtil.GlException) { throw VideoFrameProcessingException(e) }
        private var still = 0
        private var lost = false
        private var shape = 1f

        override fun configure(inputWidth: Int, inputHeight: Int): Size {
            shape = inputWidth / inputHeight.toFloat()
            return Size(inputWidth, inputHeight)
        }

        override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) = try {
            val mix = shot.mix(presentationTimeUs / 1_000 - shot.atMs)
            if (mix != null && still == 0 && !lost) stills.ask(before, size).get()?.let { still = GlUtil.createTexture(it) } ?: run { lost = true }
            val passage = shot.arrives
            val shown = mix != null && still != 0
            program.use()
            program.setBufferAttribute("aPlace", GlUtil.getNormalizedCoordinateBounds(), GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE)
            program.setSamplerTexIdUniform("uNow", inputTexId, 0)
            // Without a still both samplers read the same picture: some phones refuse an empty one.
            program.setSamplerTexIdUniform("uWas", if (still != 0) still else inputTexId, 1)
            program.setFloatUniform("uKind", if (shown) NUMBERS.getValue(passage.kind) else 0f)
            program.setFloatUniform("uMix", mix ?: 1f)
            program.setFloatUniform("uForce", passage.pace.strength.coerceIn(0, 200) / 100f)
            program.setFloatUniform("uShape", shape)
            program.setFloatsUniform("uGoes", when (passage.pace.direction) { Direction.LEFT -> floatArrayOf(-1f, 0f); Direction.RIGHT -> floatArrayOf(1f, 0f); Direction.UP -> floatArrayOf(0f, 1f); Direction.DOWN -> floatArrayOf(0f, -1f) })
            program.bindAttributesAndUniforms()
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            GlUtil.checkGlError()
        } catch (e: GlUtil.GlException) { throw VideoFrameProcessingException(e, presentationTimeUs) }

        override fun release() {
            super.release()
            try { program.delete(); if (still != 0) GlUtil.deleteTexture(still) } catch (e: GlUtil.GlException) { throw VideoFrameProcessingException(e) }
        }
    }

    private companion object {
        /** What the drawing below calls each of them. */
        val NUMBERS = listOf(Transition.CROSSFADE, Transition.WHIP, Transition.SLIDE, Transition.SPIN, Transition.IRIS, Transition.SPLIT, Transition.WIPE, Transition.BLUR, Transition.LEAK, Transition.BURN, Transition.GLITCH)
            .mapIndexed { i, kind -> kind to i + 1f }.toMap()

        const val VERTEX = """
attribute vec4 aPlace;
varying vec2 vAt;
void main() { gl_Position = aPlace; vAt = aPlace.xy * .5 + .5; }
"""
        const val FRAGMENT = """
#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
varying vec2 vAt;
uniform sampler2D uNow;
uniform sampler2D uWas;
uniform float uKind, uMix, uForce, uShape;
uniform vec2 uGoes;
const float PI = 3.14159;

vec2 inside(vec2 at) { return 1. - abs(1. - mod(at, 2.)); }
vec3 now(vec2 at) { return texture2D(uNow, inside(at)).rgb; }
// A picture given by the phone starts from its top.
vec3 was(vec2 at) { at = inside(at); return texture2D(uWas, vec2(at.x, 1. - at.y)).rgb; }
float chance(vec2 at) { return fract(sin(dot(at, vec2(12.9898, 78.233))) * 43758.5453); }
float cloud(vec2 at) {
  vec2 cell = floor(at), part = fract(at); part = part * part * (3. - 2. * part);
  return mix(mix(chance(cell), chance(cell + vec2(1., 0.)), part.x), mix(chance(cell + vec2(0., 1.)), chance(cell + vec2(1., 1.)), part.x), part.y);
}
vec3 slide(vec2 at, float far) {
  vec2 from = at - uGoes * far;
  return from.x >= 0. && from.x <= 1. && from.y >= 0. && from.y <= 1. ? was(from) : now(from + uGoes);
}

void main() {
  vec2 middle = vAt - .5;
  float most = sin(PI * uMix);
  vec3 seen;
  if (uKind < .5) seen = now(vAt);
  else if (uKind < 1.5) seen = mix(was(vAt), now(vAt), uMix);
  else if (uKind < 2.5) {
    seen = vec3(0.);
    for (int i = 0; i < 12; i++) seen += slide(vAt, clamp(uMix + (float(i) / 11. - .5) * .3 * uForce * most, 0., 1.)) / 12.;
  }
  else if (uKind < 3.5) seen = slide(vAt, uMix);
  else if (uKind < 4.5) {
    float turn = (uMix < .5 ? uMix : uMix - 1.) * 2.2 * uForce, c = cos(turn), s = sin(turn);
    vec2 flat_ = middle * vec2(uShape, 1.) / (1. + .8 * uForce * most);
    vec2 at = vec2(c * flat_.x - s * flat_.y, s * flat_.x + c * flat_.y) / vec2(uShape, 1.) + .5;
    seen = mix(was(at), now(at), smoothstep(.4, .6, uMix));
  }
  else if (uKind < 5.5) {
    float wide = length(vec2(uShape, 1.)) * .5 + .02, edge = uMix * wide - .01;
    seen = mix(now(vAt), was(vAt), smoothstep(edge - .008, edge + .008, length(middle * vec2(uShape, 1.))));
  }
  else if (uKind < 6.5) {
    vec2 along = abs(uGoes); float side = dot(middle, along);
    seen = abs(side) < uMix * .5 ? now(vAt) : was(vAt - along * (side < 0. ? -1. : 1.) * uMix * .5);
  }
  else if (uKind < 7.5) {
    float edge = 1.04 * (1. - uMix) - .02;
    seen = mix(was(vAt), now(vAt), smoothstep(edge - .02, edge + .02, dot(middle, -uGoes) + .5));
  }
  else if (uKind < 8.5) {
    vec3 old = vec3(0.), fresh = vec3(0.);
    for (int i = 0; i < 20; i++) {
      float turn = float(i) * 2.39996, far = sqrt((float(i) + .5) / 20.) * .07 * uForce * most;
      vec2 at = vAt + vec2(cos(turn) / uShape, sin(turn)) * far;
      old += was(at) / 20.; fresh += now(at) / 20.;
    }
    seen = mix(old, fresh, smoothstep(.3, .7, uMix));
  }
  else if (uKind < 9.5) {
    float ray = (vAt.x + vAt.y * .35 - (uMix * 2. - .3)) / .38;
    seen = mix(was(vAt), now(vAt), smoothstep(.25, .75, uMix)) + vec3(1., .52, .18) * exp(-ray * ray) * most * uForce;
  }
  else if (uKind < 10.5) {
    vec2 at = vAt * vec2(uShape, 1.) * 5.;
    float grain = clamp((cloud(at) * .6 + cloud(at * 2.7) * .28 + cloud(at * 7.) * .12 - .15) / .7, 0., 1.);
    float fire = uMix * 1.1 - .05, away = grain - fire;
    seen = mix(now(vAt), was(vAt) * smoothstep(0., .12, away), smoothstep(-.015, .015, away));
    seen += vec3(1., .42, .08) * exp(-abs(away) * 26.) * uForce * smoothstep(0., .08, uMix) * smoothstep(1., .92, uMix);
  }
  else {
    float beat = floor(uMix * 9.), row = floor(vAt.y * 16.);
    float push = (chance(vec2(row, beat)) - .5) * .3 * uForce * most * step(.45, chance(vec2(beat, row + 7.)));
    vec2 at = vAt + vec2(push, 0.), split = vec2(.014 * uForce * most, 0.);
    float turn = step(chance(vec2(row + 3., beat)), uMix);
    vec3 old = vec3(was(at + split).r, was(at).g, was(at - split).b), fresh = vec3(now(at + split).r, now(at).g, now(at - split).b);
    seen = mix(old, fresh, uMix <= 0. ? 0. : turn);
  }
  gl_FragColor = vec4(clamp(seen, 0., 1.), 1.);
}
"""
    }
}
