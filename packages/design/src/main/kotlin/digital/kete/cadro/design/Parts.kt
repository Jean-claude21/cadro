package digital.kete.cadro.design

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import digital.kete.cadro.domain.Format
import digital.kete.cadro.domain.Framing
import java.io.File
import kotlin.math.max

/** Slides a window of fixed length over something longer: a take, a song. Times are in milliseconds. */
@Composable
fun PartPicker(
    totalMs: Long, fromMs: Long, lengthMs: Long, onChange: (Long) -> Unit, onDone: () -> Unit, label: String, spoken: String,
    modifier: Modifier = Modifier, height: Dp = 64.dp, content: @Composable BoxScope.() -> Unit,
) = BoxWithConstraints(modifier.fillMaxWidth().height(height).clip(Medium).background(palette.soft)) {
    val wide = constraints.maxWidth.toFloat()
    val total = totalMs.coerceAtLeast(1)
    val last = (totalMs - lengthMs).coerceAtLeast(0)
    val now by rememberUpdatedState(fromMs)
    val change by rememberUpdatedState(onChange)
    content()
    val shade = palette.panel.copy(alpha = .72f)
    val left = maxWidth * (fromMs / total.toFloat())
    val width = (maxWidth * (lengthMs / total.toFloat())).coerceIn(12.dp, maxWidth)
    Box(Modifier.width(left).fillMaxHeight().background(shade))
    Box(Modifier.offset(left + width).width((maxWidth - left - width).coerceAtLeast(0.dp)).fillMaxHeight().background(shade))
    Box(Modifier.offset(left).width(width).fillMaxHeight().border(3.dp, palette.accent, Small))
    Box(
        Modifier.fillMaxSize().draggable(rememberDraggableState { change((now + (it / wide * total).toLong()).coerceIn(0, last)) }, Orientation.Horizontal, enabled = last > 0, onDragStopped = { onDone() })
            .semantics {
                contentDescription = label
                stateDescription = spoken
                progressBarRangeInfo = ProgressBarRangeInfo(fromMs.toFloat(), 0f..last.toFloat().coerceAtLeast(1f))
                setProgress { change(it.toLong().coerceIn(0, last)); onDone(); true }
            },
    )
}

/** Loudness drawn as bars, whatever the length. */
@Composable
fun Wave(levels: List<Float>, modifier: Modifier = Modifier, bars: Int = 72, color: Color = LocalContentColor.current) = Canvas(modifier.fillMaxSize()) {
    val loudest = (levels.maxOrNull() ?: 0f).coerceAtLeast(.02f)
    val step = size.width / bars
    repeat(bars) { i ->
        val part = if (levels.isEmpty()) emptyList() else levels.subList(i * levels.size / bars, max((i + 1) * levels.size / bars, i * levels.size / bars + 1).coerceAtMost(levels.size))
        val tall = ((part.maxOrNull() ?: 0f) / loudest * size.height * .8f).coerceAtLeast(2.dp.toPx())
        drawRoundRect(color, Offset(i * step, (size.height - tall) / 2), Size(step * .5f, tall), CornerRadius(step * .25f))
    }
}

/** A picture filling a vertical frame, moved with one finger and enlarged with two. Same rule as the export. */
@Composable
fun Crop(file: File?, framing: Framing, onChange: (Framing) -> Unit, onDone: () -> Unit, label: String, height: Dp, modifier: Modifier = Modifier, format: Format = Format.VERTICAL) {
    val now by rememberUpdatedState(framing)
    val change by rememberUpdatedState(onChange)
    val done by rememberUpdatedState(onDone)
    BoxWithConstraints(modifier.framed(format, height).clip(Medium).background(Color(0xFF111111)).semantics { contentDescription = label }) {
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        val size = pictureSize(file) ?: return@BoxWithConstraints Box(Modifier.fillMaxSize().background(palette.soft))
        val fill = max(w / size.width, h / size.height)
        fun overX(zoom: Float) = (size.width * fill * zoom - w) / 2
        fun overY(zoom: Float) = (size.height * fill * zoom - h) / 2
        Box(
            Modifier.fillMaxSize().pointerInput(file) {
                detectTransformGestures { _, pan, pinch, _ ->
                    val zoom = (now.zoom * pinch).coerceIn(1f, 3f)
                    val x = if (overX(zoom) > 1) now.x - pan.x / overX(zoom) else now.x
                    val y = if (overY(zoom) > 1) now.y - pan.y / overY(zoom) else now.y
                    change(Framing(zoom, x, y).safe())
                }
            }.pointerInput(file) {
                // Saves once the fingers are gone.
                awaitPointerEventScope { while (true) { val event = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Final); if (event.changes.none { it.pressed }) done() } }
            },
            Alignment.Center,
        ) {
            Picture(
                file,
                Modifier.requiredSizePx(size.width * fill, size.height * fill).graphicsLayer {
                    scaleX = framing.zoom; scaleY = framing.zoom
                    translationX = -framing.x * overX(framing.zoom); translationY = -framing.y * overY(framing.zoom)
                },
                large = true,
            )
        }
    }
}
