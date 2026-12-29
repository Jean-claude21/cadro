package digital.kete.cadro.design

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

val Small = RoundedCornerShape(6.dp)
val Medium = RoundedCornerShape(8.dp)
val Large = RoundedCornerShape(12.dp)

@Composable
fun Glyph(icon: Icon, size: Dp = 20.dp, tint: Color = LocalContentColor.current, modifier: Modifier = Modifier) {
    val path = remember(icon) { PathParser().parsePathString(icon.data).toPath() }
    Canvas(modifier.size(size)) {
        scale(this.size.width / 24f, Offset.Zero) { drawPath(path, tint, style = Stroke(1.7f, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
    }
}

@Composable
fun IconAction(icon: Icon, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, bordered: Boolean = false, dark: Boolean = false) {
    Box(
        modifier.size(48.dp).clip(Small).then(if (dark) Modifier.background(Color(0xD6121212)) else if (bordered) Modifier.border(1.dp, palette.line2, Small) else Modifier)
            .clickable(enabled, role = Role.Button, onClick = onClick).semantics { contentDescription = label }.alpha(if (enabled) 1f else .35f),
        Alignment.Center,
    ) { if (dark) Glyph(icon, tint = Color.White) else Glyph(icon) }
}

enum class Look { PRIMARY, PLAIN, GHOST, BAD, SMALL }

@Composable
fun Action(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, look: Look = Look.PLAIN, icon: Icon? = null, enabled: Boolean = true, fill: Color? = null) {
    val p = palette
    val back = fill ?: when (look) { Look.PRIMARY -> p.accent; Look.GHOST, Look.BAD -> Color.Transparent; else -> p.panel }
    val ink = when { fill != null -> Color.White; look == Look.PRIMARY -> p.onAccent; look == Look.BAD -> p.badInk; look == Look.GHOST -> p.text; else -> p.accent }
    val edge = when { fill != null -> fill; look == Look.PRIMARY || look == Look.PLAIN -> p.accent; look == Look.SMALL -> p.line2; else -> Color.Transparent }
    Row(
        modifier.heightIn(min = 48.dp).clip(Small).background(back).border(BorderStroke(if (look == Look.SMALL) 1.dp else 1.5.dp, edge), Small)
            .clickable(enabled, role = Role.Button, onClick = onClick).alpha(if (enabled) 1f else .35f).padding(horizontal = 12.dp, vertical = 8.dp),
        Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
    ) {
        CompositionLocalProvider(LocalContentColor provides ink) {
            icon?.let { Glyph(it, 18.dp) }
            Text(label, style = if (look == Look.SMALL) Type.label else Type.button, textAlign = TextAlign.Center)
        }
    }
}

/** The top line of a screen. Without [onBack], the title is the page's own. */
@Composable
fun TopLine(title: String, onBack: (() -> Unit)? = null, backLabel: String = "", backIcon: Icon = Icon.Back, right: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) IconAction(backIcon, backLabel, onBack) else Spacer(Modifier.width(6.dp))
        Text(title, Modifier.weight(1f).padding(horizontal = 6.dp).semantics { heading() }, style = if (onBack != null) Type.title else Type.page, maxLines = 2, overflow = TextOverflow.Ellipsis)
        right()
    }
}

@Composable
fun Heading(text: String, first: Boolean = false) =
    Text(text, Modifier.padding(top = if (first) 0.dp else 24.dp, bottom = 4.dp).semantics { heading() }, style = Type.heading)

@Composable
fun Quiet(text: String, modifier: Modifier = Modifier, oneLine: Boolean = false, align: TextAlign? = null) =
    Text(text, modifier, color = palette.text2, style = Type.small, maxLines = if (oneLine) 1 else Int.MAX_VALUE, overflow = TextOverflow.Ellipsis, textAlign = align)

@Composable
fun Figure(text: String, modifier: Modifier = Modifier, color: Color = LocalContentColor.current, style: TextStyle = Type.mono) =
    Text(text, modifier, color = color, style = style, maxLines = 1)

/** Text that shrinks to stay on one line: large numbers read from a distance. */
@Composable
fun Huge(text: String, color: Color = LocalContentColor.current, modifier: Modifier = Modifier) =
    BasicText(text, modifier, style = Type.huge.copy(color = color, textAlign = TextAlign.Center), maxLines = 1, autoSize = TextAutoSize.StepBased(Type.name.fontSize, Type.huge.fontSize))

@Composable
fun Line(inset: Dp = 0.dp) = Spacer(Modifier.padding(start = inset).fillMaxWidth().heightIn(min = 1.dp, max = 1.dp).background(palette.line))

/** Something to read and what acts on it, side by side; with large text the action goes below, so that words stay whole. */
@Composable
fun Beside(modifier: Modifier = Modifier, act: (@Composable () -> Unit)?, read: @Composable (Modifier) -> Unit) =
    if (LocalDensity.current.fontScale > 1.3f) Column(modifier.fillMaxWidth().padding(vertical = 8.dp), Arrangement.spacedBy(8.dp), Alignment.End) { read(Modifier.fillMaxWidth()); act?.invoke() }
    else Row(modifier.fillMaxWidth().padding(vertical = 8.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { read(Modifier.weight(1f)); act?.invoke() }

/** One line of a list: optional picture, a name, something quieter, then what it does. */
@Composable
fun Item(
    title: String, modifier: Modifier = Modifier, detail: String? = null, icon: Icon? = null, onClick: (() -> Unit)? = null, minHeight: Dp = 60.dp,
    bold: Boolean = true, chevron: Boolean = onClick != null, wrap: Boolean = true, lead: (@Composable () -> Unit)? = null, trail: (@Composable RowScope.() -> Unit)? = null,
) {
    Row(
        modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier).heightIn(min = minHeight).padding(vertical = 8.dp),
        Arrangement.spacedBy(13.dp), Alignment.CenterVertically,
    ) {
        lead?.invoke()
        icon?.let { Glyph(it, 22.dp) }
        Column(Modifier.weight(1f)) {
            Text(title, style = if (bold) Type.strong else Type.body)
            if (!detail.isNullOrEmpty()) Quiet(detail, oneLine = !wrap)
        }
        trail?.invoke(this)
        if (chevron) Glyph(Icon.Chevron, 18.dp)
    }
}

@Composable
fun Tag(text: String, warn: Boolean = false, icon: Icon? = null, modifier: Modifier = Modifier) {
    Row(modifier.clip(RoundedCornerShape(4.dp)).background(if (warn) palette.orangeSoft else palette.soft).heightIn(min = 22.dp).padding(horizontal = 7.dp), Arrangement.spacedBy(5.dp), Alignment.CenterVertically) {
        val ink = if (warn) palette.orange else palette.text2
        icon?.let { Glyph(it, 14.dp, ink) }
        Text(text, color = ink, style = Type.tiny, maxLines = 1)
    }
}

fun Modifier.dashed(color: Color, radius: Dp) = drawBehind {
    val w = 1.dp.toPx()
    drawRoundRect(color, Offset(w / 2, w / 2), Size(size.width - w, size.height - w), CornerRadius(radius.toPx()), Stroke(w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx()))))
}

@Composable
fun Logo(size: Dp) = Canvas(Modifier.size(size)) {
    val u = this.size.width / 24f
    drawRoundRect(Color.White, Offset(.4f * u, .4f * u), Size(23.2f * u, 23.2f * u), CornerRadius(4.6f * u))
    drawRoundRect(Color(0xFFD5D7D6), Offset(.4f * u, .4f * u), Size(23.2f * u, 23.2f * u), CornerRadius(4.6f * u), Stroke(.8f * u))
    val mark = PathParser().parsePathString("M12.4 6.7H9.2A2.5 2.5 0 0 0 6.7 9.2V14.8A2.5 2.5 0 0 0 9.2 17.3H12.4M14.3 6.7H18M14.3 17.3H18").toPath()
    scale(u, Offset.Zero) { drawPath(mark, Color(0xFF1C1C1E), style = Stroke(2.4f)) }
    drawCircle(Color(0xFFD92D20), 2.1f * u, Offset(13.1f * u, 12f * u))
}

/** The bottom actions of a screen, one or two side by side. */
@Composable
fun Foot(modifier: Modifier = Modifier, line: Boolean = true, content: @Composable ColumnScope.() -> Unit) = Column(modifier.fillMaxWidth()) {
    if (line) Line()
    Column(Modifier.fillMaxWidth().padding(20.dp, 12.dp, 20.dp, 8.dp), Arrangement.spacedBy(10.dp), content = content)
}

/** Two choices of the same weight; with large text one goes below the other, unless they [always] fit. */
@Composable
fun SideBySide(left: @Composable (Modifier) -> Unit, always: Boolean = false, right: @Composable (Modifier) -> Unit) =
    if (!always && LocalDensity.current.fontScale > 1.3f) Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) { left(Modifier.fillMaxWidth()); right(Modifier.fillMaxWidth()) }
    else Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) { left(Modifier.weight(1f)); right(Modifier.weight(1f)) }

@Composable
fun Message(title: String, text: String? = null) = Column(Modifier.widthIn(max = 480.dp)) {
    Text(title, Modifier.semantics { heading() }, style = Type.big)
    if (text != null) Text(text, Modifier.padding(top = 8.dp), color = palette.text2)
}
