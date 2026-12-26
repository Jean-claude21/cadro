package digital.kete.cadro.design

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import digital.kete.cadro.domain.Format
import digital.kete.cadro.domain.Project
import digital.kete.cadro.domain.Section
import digital.kete.cadro.domain.TakeKind
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The small picture that stands for a media file. The media package writes it next to the file. */
fun thumbOf(file: String) = File("$file.thumb.jpg")

private val cache = object : LruCache<String, Bitmap>(24 * 1024) { override fun sizeOf(key: String, value: Bitmap) = value.byteCount / 1024 }

/** Shows a picture file, decoded once at a reasonable size. */
@Composable
fun Picture(file: File?, modifier: Modifier = Modifier, large: Boolean = false, scale: ContentScale = ContentScale.Crop) {
    val target = if (large) 1080 else 360
    val key = file?.let { "${it.path}:${it.lastModified()}:$target" }
    val bitmap by produceState(key?.let(cache::get), key) {
        // The one before stays on screen until the new one is ready, never longer.
        value = if (file == null || key == null) null else cache.get(key) ?: withContext(Dispatchers.IO) { decode(file, target)?.also { cache.put(key, it) } }
    }
    bitmap?.let { Image(it.asImageBitmap(), null, modifier, contentScale = scale) } ?: Box(modifier.background(palette.soft))
}

private fun decode(file: File, target: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, bounds)
    var sample = 1
    while (minOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= target) sample *= 2
    return BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
}

/** The place of a section in a list: its picture, or its number while it is empty. */
@Composable
fun Thumb(section: Section, number: Int, modifier: Modifier = Modifier.size(52.dp, 66.dp), badge: Boolean = true) {
    val take = section.take
    if (take == null) return Box(modifier.dashed(palette.dash, 8.dp), Alignment.Center) { Figure("$number", color = palette.text2) }
    Box(modifier.clip(Medium)) {
        Picture(thumbOf(take.shownFile), Modifier.fillMaxSize())
        if (badge) Box(Modifier.align(Alignment.BottomStart).padding(4.dp).size(21.dp).clip(RoundedCornerShape(5.dp)).background(Color(0xD6121212)), Alignment.Center) {
            Glyph(if (take.kind == TakeKind.PICTURE) Icon.Photo else Icon.Camera, 13.dp, Color.White)
        }
    }
}

/** The rhythm of a video: one block per section, as wide as it is long. */
@Composable
fun Band(sections: List<Section>, modifier: Modifier = Modifier, height: Dp = 36.dp, now: String? = null, onPick: ((Section) -> Unit)? = null) =
    Row(modifier.fillMaxWidth().height(height).clearAndSetSemantics { }, Arrangement.spacedBy(2.dp)) {
        sections.forEach { section ->
            BandBlock(section, Modifier.weight(section.lengthMs.toFloat().coerceAtLeast(1f)).fillMaxHeight(), section.id == now, onPick)
        }
    }

@Composable
private fun BandBlock(section: Section, modifier: Modifier, now: Boolean, onPick: ((Section) -> Unit)?) {
    val shape = RoundedCornerShape(3.dp)
    val take = section.take
    val press = if (onPick != null) Modifier.clickableQuietly { onPick(section) } else Modifier
    Box(modifier.clip(shape).then(press).then(
        when {
            now -> Modifier.background(palette.accent.copy(alpha = if (palette.dark) .3f else .1f)).border(2.dp, palette.accent, shape)
            take == null -> Modifier.dashed(palette.dash, 3.dp)
            else -> Modifier
        },
    )) {
        if (take != null) Picture(thumbOf(take.shownFile), Modifier.fillMaxSize().padding(if (now) 2.dp else 0.dp))
        if (section.overMs > 0) Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(4.dp).background(palette.orange))
    }
}

@Composable
fun Band(project: Project, modifier: Modifier = Modifier, height: Dp = 36.dp, now: String? = null) = Band(project.sections, modifier, height, now)

/** Empty blocks, for a template. */
@Composable
fun Rhythm(seconds: List<Int>, modifier: Modifier = Modifier, height: Dp = 20.dp) = Row(modifier.fillMaxWidth().height(height).clearAndSetSemantics { }, Arrangement.spacedBy(2.dp)) {
    seconds.forEach { Box(Modifier.weight(it.toFloat()).fillMaxHeight().dashed(palette.dash, 3.dp)) }
}

/** The shape of the video: [long] is its longest side, less when there is no room. */
fun Modifier.framed(format: Format, long: Dp): Modifier =
    if (format == Format.VERTICAL) size(long * 9 / 16, long) else widthIn(max = long).fillMaxWidth().aspectRatio(16 / 9f)

/** A picture of the video, with whatever is drawn over it. */
@Composable
fun Frame(file: File?, height: Dp, modifier: Modifier = Modifier, format: Format = Format.VERTICAL, inner: @Composable BoxScope.() -> Unit = {}) = Box(modifier.framed(format, height).clip(Medium).background(Color(0xFF111111))) {
    Picture(file, Modifier.fillMaxSize(), large = true)
    inner()
}

/** The size of a picture file, null while it is read or when there is none. */
@Composable
internal fun pictureSize(file: File?): androidx.compose.ui.geometry.Size? = produceState<androidx.compose.ui.geometry.Size?>(null, file?.path, file?.lastModified()) {
    value = file?.let { withContext(Dispatchers.IO) { BitmapFactory.Options().apply { inJustDecodeBounds = true; BitmapFactory.decodeFile(it.path, this) }.takeIf { o -> o.outWidth > 0 }?.let { o -> androidx.compose.ui.geometry.Size(o.outWidth.toFloat(), o.outHeight.toFloat()) } } }
}.value

@Composable
internal fun Modifier.requiredSizePx(width: Float, height: Float): Modifier = with(androidx.compose.ui.platform.LocalDensity.current) { requiredSize(width.toDp(), height.toDp()) }
