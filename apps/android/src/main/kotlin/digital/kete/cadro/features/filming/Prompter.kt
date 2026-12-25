package digital.kete.cadro.features.filming

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import digital.kete.cadro.design.Medium
import digital.kete.cadro.design.Type
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

/** What to say, just under the lens. It moves only while filming, at the pace of the section. */
@Composable
internal fun Prompter(text: String, running: Boolean, lengthMs: Long, modifier: Modifier = Modifier) {
    val scroll = remember(text) { ScrollState(0) }
    LaunchedEffect(text, running) {
        if (!running) { scroll.scrollTo(0); return@LaunchedEffect }
        // The first line is read before anything moves; the last one stays until the end.
        val still = lengthMs * 15 / 100
        delay(still)
        val far = snapshotFlow { scroll.maxValue }.first { it != Int.MAX_VALUE }
        if (far > 0) scroll.animateScrollBy(far.toFloat(), tween((lengthMs - 2 * still).toInt().coerceAtLeast(1), easing = LinearEasing))
    }
    // Large letters already: three lines must stay visible on a small phone.
    val style = if (LocalDensity.current.fontScale > 1.3f) Type.title else Type.say
    Box(modifier.fillMaxWidth().heightIn(max = 106.dp).clip(Medium).background(Color(0xC7000000)).padding(14.dp, 10.dp)) {
        Text(text, Modifier.verticalScroll(scroll, enabled = !running), color = Color.White, style = style)
    }
}
