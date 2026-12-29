package digital.kete.cadro.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import digital.kete.cadro.domain.Cover
import digital.kete.cadro.domain.Project
import digital.kete.cadro.domain.TakeKind
import digital.kete.cadro.domain.Timeline
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max

/** Draws the picture that stands for a video. What is shown and what is saved come from here. */
class Covers(context: Context) {
    private val painter = TextPainter(context)

    /** [wide]: the width wanted. Null when the picture cannot be read. */
    suspend fun draw(project: Project, cover: Cover, wide: Int = project.format.width): Bitmap? = withContext(Dispatchers.Default) {
        val shot = Timeline.of(project, false).shotAt(cover.atMs) ?: return@withContext null
        val take = shot.take
        val source = runCatching {
            if (take.kind == TakeKind.PICTURE) BitmapFactory.decodeFile(take.shownFile)
            else Thumbs.frame(take.shownFile, (take.startMs + (cover.atMs - shot.atMs) * take.speed / 100).coerceAtMost(take.startMs + take.keptMs - 1), 1_080)
        }.getOrNull() ?: return@withContext null
        val w = wide.toFloat()
        val h = w * project.format.height / project.format.width
        Bitmap.createBitmap(wide, h.toInt(), Bitmap.Config.ARGB_8888).also { to ->
            val canvas = Canvas(to)
            // The same part of the picture as in the video.
            val scale = max(w / source.width, h / source.height) * take.framing.zoom
            val left = (w - source.width * scale) / 2 * (1 + take.framing.x)
            val top = (h - source.height * scale) / 2 * (1 + take.framing.y)
            canvas.drawBitmap(source, null, RectF(left, top, left + source.width * scale, top + source.height * scale), Paint(Paint.FILTER_BITMAP_FLAG))
            painter.draw(canvas, w, h, cover.text, project.textStyle, cover.position, TITLE, project.dress)
            painter.logo(canvas, w, h, project.dress)
        }
    }

    private companion object {
        /** Read in a small square among many others. */
        const val TITLE = 1.5f
    }
}
