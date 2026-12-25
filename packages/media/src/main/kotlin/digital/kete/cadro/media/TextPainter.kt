package digital.kete.cadro.media

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.text.LineBreaker
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import digital.kete.cadro.design.R
import digital.kete.cadro.domain.TextPosition
import digital.kete.cadro.domain.TextStyle

/** Draws a text on a vertical picture. The screen and the export use this same code. */
class TextPainter(context: Context) {
    private val font: Typeface = context.resources.getFont(R.font.manrope)

    fun draw(canvas: Canvas, width: Float, height: Float, text: String, style: TextStyle, position: TextPosition, scale: Float = 1f) {
        if (text.isBlank()) return
        val large = style == TextStyle.LARGE
        val size = height / 22f * scale * if (large) 1.5f else 1f
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = font
            fontVariationSettings = "'wght' ${if (large) 800 else 700}"
            textSize = size
            letterSpacing = if (large) -.03f else 0f
            color = if (style == TextStyle.LABEL) Color.rgb(22, 22, 23) else Color.WHITE
            if (style == TextStyle.CLEAN) setShadowLayer(size * .3f, 0f, size * .08f, Color.argb(225, 0, 0, 0))
            if (large) setShadowLayer(size * .5f, 0f, size * .08f, Color.argb(217, 0, 0, 0))
        }
        val side = if (style == TextStyle.BAND) size * .5f else if (style == TextStyle.LABEL) size * .6f else 0f
        val room = (width * .86f - 2 * side).toInt().coerceAtLeast(1)
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, room)
            .setAlignment(if (style == TextStyle.LABEL) Layout.Alignment.ALIGN_NORMAL else Layout.Alignment.ALIGN_CENTER)
            .setIncludePad(false).setMaxLines(5).setBreakStrategy(LineBreaker.BREAK_STRATEGY_BALANCED).build()
        val step = size * if (large) 1.1f else 1.45f
        val block = step * layout.lineCount
        val top = if (position == TextPosition.TOP) height * .09f else height * .81f - block
        val left = width * .07f + side
        val metrics = paint.fontMetrics
        val back = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (style == TextStyle.LABEL) Color.WHITE else Color.argb(230, 18, 18, 18) }
        val radius = size * .17f
        for (pass in 0..1) for (line in 0 until layout.lineCount) {
            val middle = top + step * (line + .5f)
            val from = left + layout.getLineLeft(line)
            val to = left + layout.getLineRight(line)
            if (pass == 0) {
                if (side > 0) canvas.drawRoundRect(RectF(from - side, middle - step / 2 - size * .02f, to + side, middle + step / 2 + size * .02f), radius, radius, back)
            } else {
                val words = text.substring(layout.getLineStart(line), layout.getLineVisibleEnd(line))
                canvas.drawText(words, from, middle - (metrics.ascent + metrics.descent) / 2, paint)
            }
        }
    }
}

/** The text as it will come out, over a picture on screen. */
@Composable
fun TextOnVideo(text: String, style: TextStyle, position: TextPosition, modifier: Modifier = Modifier, size: Float = 1f) {
    val context = LocalContext.current
    val painter = remember { TextPainter(context) }
    Canvas(modifier.fillMaxSize().semantics { contentDescription = text }) { drawIntoCanvas { painter.draw(it.nativeCanvas, this.size.width, this.size.height, text, style, position, size) } }
}
