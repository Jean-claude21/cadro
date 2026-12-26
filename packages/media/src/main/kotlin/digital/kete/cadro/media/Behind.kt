package digital.kete.cadro.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.opengl.GLES20
import androidx.annotation.OptIn
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram
import digital.kete.cadro.domain.Backdrop
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Where somebody is in a picture: one byte per point, 0 for the place behind, 255 for the person. */
class Outline(val width: Int, val height: Int, val bytes: ByteBuffer)

/** Finds people. The one that comes with the app lives in the vision package. */
fun interface PersonFinder { fun find(picture: Bitmap): Outline }

/** Keeps the person and changes what is behind, picture after picture. */
@OptIn(UnstableApi::class)
internal class Behind(private val person: PersonFinder, private val backdrop: Backdrop, private val tint: Int?, private val picture: File?) : GlEffect {
    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram = Program(person, backdrop, tint, picture)

    private class Program(private val person: PersonFinder, private val backdrop: Backdrop, tint: Int?, private val file: File?) : BaseGlShaderProgram(false, 1) {
        private class Sheet(val texture: Int, val frame: Int)

        private val copy = program(COPY)
        private val soften = program(SOFTEN)
        private val join = program(JOIN)
        private var out = Size(1, 1)
        private var small = Size(1, 1)
        private var seen: Sheet? = null
        private var soft: Sheet? = null
        private var mask = 0
        private var place = 0
        private var placeShape = 1f
        private lateinit var pixels: ByteBuffer
        private lateinit var bitmap: Bitmap
        private val plain = when (backdrop) {
            Backdrop.WHITE -> 0xF4F4F2
            Backdrop.TINT -> tint ?: 0x161617
            else -> 0x161617
        }.let { floatArrayOf((it shr 16 and 0xFF) / 255f, (it shr 8 and 0xFF) / 255f, (it and 0xFF) / 255f) }

        private fun program(fragment: String) = GlProgram(VERTEX, fragment).apply {
            setBufferAttribute("aPosition", GlUtil.getNormalizedCoordinateBounds(), GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE)
        }

        override fun configure(inputWidth: Int, inputHeight: Int): Size {
            free()
            out = Size(inputWidth, inputHeight)
            val scale = LONG_SIDE / maxOf(inputWidth, inputHeight).toFloat()
            small = Size((inputWidth * scale / 4).toInt() * 4, (inputHeight * scale / 4).toInt() * 4)
            seen = sheet()
            soft = sheet()
            pixels = ByteBuffer.allocateDirect(small.width * small.height * 4).order(ByteOrder.nativeOrder())
            bitmap = Bitmap.createBitmap(small.width, small.height, Bitmap.Config.ARGB_8888)
            if (backdrop == Backdrop.PICTURE) BitmapFactory.decodeFile(checkNotNull(file) { "no picture to put behind" }.path)!!.let { place = GlUtil.createTexture(it); smooth(place); placeShape = it.width / it.height.toFloat() }
            return out
        }

        private fun sheet(): Sheet = GlUtil.createTexture(small.width, small.height, false).let { smooth(it); Sheet(it, GlUtil.createFboForTexture(it)) }

        private fun smooth(texture: Int) {
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texture)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        }

        override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) = try {
            val target = IntArray(1)
            GLES20.glGetIntegerv(GLES20.GL_FRAMEBUFFER_BINDING, target, 0)
            // Drawn upside down, so that the first line read is the top of the picture.
            GlUtil.focusFramebufferUsingCurrentContext(seen!!.frame, small.width, small.height)
            draw(copy) { setSamplerTexIdUniform("uPicture", inputTexId, 0) }
            pixels.rewind()
            GLES20.glPixelStorei(GLES20.GL_PACK_ALIGNMENT, 4)
            GLES20.glReadPixels(0, 0, small.width, small.height, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, pixels)
            pixels.rewind()
            bitmap.copyPixelsFromBuffer(pixels)
            keep(person.find(bitmap))
            if (backdrop == Backdrop.BLUR) {
                GlUtil.focusFramebufferUsingCurrentContext(soft!!.frame, small.width, small.height)
                draw(soften) {
                    setSamplerTexIdUniform("uPicture", seen!!.texture, 0)
                    setSamplerTexIdUniform("uMask", mask, 1)
                    setFloatsUniform("uStep", floatArrayOf(2.4f / small.width, 2.4f / small.height))
                }
            }
            GlUtil.focusFramebufferUsingCurrentContext(target[0], out.width, out.height)
            draw(join) {
                val shape = out.width / out.height.toFloat()
                setSamplerTexIdUniform("uPicture", inputTexId, 0)
                setSamplerTexIdUniform("uMask", mask, 1)
                setSamplerTexIdUniform("uPlace", when (backdrop) { Backdrop.BLUR -> soft!!.texture; Backdrop.PICTURE -> place; else -> mask }, 2)
                setFloatsUniform("uPlain", plain)
                setFloatUniform("uFlat", if (backdrop == Backdrop.BLUR || backdrop == Backdrop.PICTURE) 0f else 1f)
                // The picture fills the frame and keeps its middle.
                setFloatsUniform("uFill", if (backdrop == Backdrop.PICTURE) floatArrayOf(minOf(1f, shape / placeShape), minOf(1f, placeShape / shape)) else floatArrayOf(1f, 1f))
            }
        } catch (e: GlUtil.GlException) { throw VideoFrameProcessingException(e, presentationTimeUs) }
        catch (e: RuntimeException) { throw VideoFrameProcessingException(e, presentationTimeUs) }

        private fun draw(program: GlProgram, with: GlProgram.() -> Unit) {
            program.use()
            program.with()
            program.bindAttributesAndUniforms()
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            GlUtil.checkGlError()
        }

        private fun keep(outline: Outline) {
            if (mask == 0) IntArray(1).let { GLES20.glGenTextures(1, it, 0); mask = it[0]; smooth(mask) }
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, mask)
            GLES20.glPixelStorei(GLES20.GL_UNPACK_ALIGNMENT, 1)
            outline.bytes.rewind()
            GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_LUMINANCE, outline.width, outline.height, 0, GLES20.GL_LUMINANCE, GLES20.GL_UNSIGNED_BYTE, outline.bytes)
            GLES20.glPixelStorei(GLES20.GL_UNPACK_ALIGNMENT, 4)
        }

        private fun free() {
            listOfNotNull(seen, soft).forEach { GlUtil.deleteFbo(it.frame); GlUtil.deleteTexture(it.texture) }
            listOf(mask, place).filter { it != 0 }.forEach(GlUtil::deleteTexture)
            seen = null; soft = null; mask = 0; place = 0
        }

        override fun release() {
            super.release()
            try { free(); listOf(copy, soften, join).forEach(GlProgram::delete) } catch (e: GlUtil.GlException) { throw VideoFrameProcessingException(e) }
        }
    }

    private companion object {
        const val LONG_SIDE = 512
        const val VERTEX = """
            attribute vec4 aPosition;
            varying vec2 at;
            void main() { gl_Position = aPosition; at = aPosition.xy * .5 + .5; }"""
        /** Turned over: the top of the picture comes first. The mask and the blur are kept that way too. */
        const val COPY = """
            precision mediump float;
            varying vec2 at;
            uniform sampler2D uPicture;
            void main() { gl_FragColor = vec4(texture2D(uPicture, vec2(at.x, 1. - at.y)).rgb, 1.); }"""
        /** A wide blur that takes nothing from the person, or a halo would follow them. */
        const val SOFTEN = """
            precision highp float;
            varying vec2 at;
            uniform sampler2D uPicture;
            uniform sampler2D uMask;
            uniform vec2 uStep;
            void main() {
                vec3 sum = vec3(0.);
                float all = 0.;
                for (int y = -5; y <= 5; y++) for (int x = -5; x <= 5; x++) {
                    vec2 near = vec2(float(x), float(y));
                    vec2 there = at + near * uStep;
                    float weight = exp(-dot(near, near) / 14.) * (1.02 - texture2D(uMask, there).r);
                    sum += texture2D(uPicture, there).rgb * weight;
                    all += weight;
                }
                gl_FragColor = vec4(sum / all, 1.);
            }"""
        const val JOIN = """
            precision highp float;
            varying vec2 at;
            uniform sampler2D uPicture;
            uniform sampler2D uMask;
            uniform sampler2D uPlace;
            uniform vec3 uPlain;
            uniform float uFlat;
            uniform vec2 uFill;
            void main() {
                vec2 over = vec2(at.x, 1. - at.y);
                float person = smoothstep(.35, .75, texture2D(uMask, over).r);
                vec3 behind = mix(texture2D(uPlace, (over - .5) * uFill + .5).rgb, uPlain, uFlat);
                gl_FragColor = vec4(mix(behind, texture2D(uPicture, at).rgb, person), 1.);
            }"""
    }
}
