package digital.kete.cadro.media

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A few pictures of a video, side by side, from its start to its end. */
@Composable
fun Filmstrip(file: String, lengthMs: Long, count: Int = 7, fromMs: Long = 0) {
    val frames by produceState(emptyList<ImageBitmap>(), file, fromMs, lengthMs) {
        value = emptyList()
        repeat(count) { i -> withContext(Dispatchers.IO) { runCatching { Thumbs.frame(file, fromMs + lengthMs * (2 * i + 1) / (2 * count), 120) }.getOrNull() }?.let { value = value + it.asImageBitmap() } }
    }
    Row(Modifier.fillMaxSize()) { repeat(count) { i -> Box(Modifier.weight(1f).fillMaxHeight()) { frames.getOrNull(i)?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) } } } }
}
