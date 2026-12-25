package digital.kete.cadro.features.filming

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import digital.kete.cadro.R
import digital.kete.cadro.design.Action
import digital.kete.cadro.design.Foot
import digital.kete.cadro.design.Glyph
import digital.kete.cadro.design.Icon
import digital.kete.cadro.design.IconAction
import digital.kete.cadro.design.Item
import digital.kete.cadro.design.Line
import digital.kete.cadro.design.Look
import digital.kete.cadro.design.Medium
import digital.kete.cadro.design.Picture
import digital.kete.cadro.design.Quiet
import digital.kete.cadro.design.Range
import digital.kete.cadro.design.Sheet
import digital.kete.cadro.design.SideBySide
import digital.kete.cadro.design.Small
import digital.kete.cadro.design.TopLine
import digital.kete.cadro.design.Type
import digital.kete.cadro.design.dashed
import digital.kete.cadro.design.palette
import digital.kete.cadro.design.thumbOf
import digital.kete.cadro.domain.filming.Advice
import digital.kete.cadro.ui.rememberExample

private val Amber = Color(0xFFF3B36B)
private val OnAmber = Color(0xFF2A1804)

/** Asked once, before the first take. Silence is a real answer. */
@Composable
internal fun AskGuide(onLeave: () -> Unit, onAnswer: (Boolean) -> Unit) = Column(Modifier.fillMaxSize().background(Color(0xAD000000)).safeDrawingPadding()) {
    val example = rememberExample()
    TopLine("", onLeave, stringResource(R.string.film_leave), Icon.Close)
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), Arrangement.Center) {
        Text(stringResource(R.string.guide_ask_title), Modifier.semantics { heading() }, style = Type.big)
        Text(stringResource(R.string.guide_ask_text), Modifier.padding(top = 8.dp), style = Type.info)
        Row(Modifier.padding(top = 18.dp).clip(Small).clickable(role = Role.Button, onClick = example.play).heightIn(min = 54.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            Glyph(Icon.Play, 24.dp)
            Text(stringResource(R.string.guide_hear), style = Type.title)
        }
        if (example.failed) Text(stringResource(R.string.guide_no_voice), color = Amber, style = Type.strong)
    }
    Foot(line = false) {
        Action(stringResource(R.string.guide_yes), { onAnswer(true) }, Modifier.fillMaxWidth(), Look.PRIMARY, Icon.Loud)
        Action(stringResource(R.string.guide_no), { onAnswer(false) }, Modifier.fillMaxWidth(), Look.GHOST)
    }
}

/** Light, sound, frame, space: read one after the other while the person takes place. */
@Composable
internal fun Checking(check: Check, onLeave: () -> Unit, onAgain: () -> Unit, onPass: () -> Unit) = Column(Modifier.fillMaxSize().background(Color(0xAD000000)).safeDrawingPadding()) {
    val problem = check.problem?.takeIf { check.over }
    TopLine("", onLeave, stringResource(R.string.film_leave), Icon.Close)
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), Arrangement.Bottom) {
        Text(
            stringResource(when (problem) { null -> if (check.over) R.string.check_good else R.string.check_now; Finding.DARK -> R.string.check_dark; Finding.NOISY -> R.string.check_noisy; Finding.MUTED -> R.string.check_muted; Finding.LEANING -> R.string.check_leaning; else -> R.string.check_space }),
            Modifier.padding(bottom = 6.dp).semantics { heading(); liveRegion = LiveRegionMode.Polite }, style = Type.big,
        )
        if (problem != null) Text(stringResource(when (problem) { Finding.DARK -> R.string.check_dark_text; Finding.NOISY -> R.string.check_noisy_text; Finding.MUTED -> R.string.check_muted_text; Finding.LEANING -> R.string.check_leaning_text; else -> R.string.check_space_text }), Modifier.padding(bottom = 8.dp), style = Type.info)
        Point.entries.forEachIndexed { i, point ->
            if (i > 0) Line()
            val found = check.found[point]
            val ink = if (found?.bad == true) Amber else Color.White
            Row(Modifier.fillMaxWidth().heightIn(min = 54.dp).semantics(true) { }, Arrangement.spacedBy(11.dp), Alignment.CenterVertically) {
                Glyph(when (point) { Point.LIGHT -> Icon.Photo; Point.SOUND -> Icon.Mic; Point.FRAME -> Icon.Camera; Point.SPACE -> Icon.Film }, 24.dp, ink)
                val name = stringResource(when (point) { Point.LIGHT -> R.string.check_light; Point.SOUND -> R.string.sound; Point.FRAME -> R.string.check_frame; Point.SPACE -> R.string.check_room })
                // Large letters: one under the other, or words would be cut.
                if (LocalDensity.current.fontScale > 1.3f) Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
                    Text(name, color = ink, style = Type.strong)
                    Text(finding(point, found, check.minutes), color = ink, style = Type.small)
                } else {
                    Text(name, color = ink, style = Type.info.copy(fontWeight = Type.strong.fontWeight))
                    Text(finding(point, found, check.minutes), Modifier.weight(1f), color = ink, style = Type.small, textAlign = TextAlign.End)
                }
                if (found == null) Box(Modifier.size(22.dp), Alignment.Center) { Box(Modifier.size(6.dp).clip(CircleShape).background(palette.text2)) }
                else Glyph(if (found.bad) Icon.Alert else Icon.Check, 22.dp, ink)
            }
        }
    }
    Foot(Modifier.padding(top = 8.dp), line = false) {
        if (problem != null) Action(stringResource(R.string.check_again), onAgain, Modifier.fillMaxWidth(), Look.PRIMARY, Icon.Undo)
        Action(stringResource(if (problem != null) R.string.check_anyway else R.string.check_skip), onPass, Modifier.fillMaxWidth(), Look.GHOST)
    }
}

@Composable
private fun finding(point: Point, found: Finding?, minutes: Int): String = when (found) {
    null -> stringResource(R.string.check_waiting)
    Finding.GOOD -> when (point) { Point.LIGHT -> stringResource(R.string.found_light); Point.SOUND -> stringResource(R.string.found_sound); Point.FRAME -> stringResource(R.string.found_level); Point.SPACE -> minutes.coerceAtMost(99).let { pluralStringResource(R.plurals.found_minutes, it, it) } }
    Finding.UNKNOWN -> stringResource(R.string.found_unknown)
    Finding.FLAT -> stringResource(R.string.found_flat)
    Finding.NO_MICROPHONE -> stringResource(R.string.found_no_microphone)
    Finding.DARK -> stringResource(R.string.found_dark)
    Finding.NOISY -> stringResource(R.string.found_noisy)
    Finding.MUTED -> stringResource(R.string.found_muted)
    Finding.LEANING -> stringResource(R.string.found_leaning)
    Finding.LITTLE_SPACE -> pluralStringResource(R.plurals.found_minutes, minutes, minutes)
}

/** What the guide says, large enough to be read from where the person stands. */
@Composable
internal fun Tell(text: String, warn: Boolean, aloud: Boolean, modifier: Modifier = Modifier) = Row(
    modifier.fillMaxWidth().clip(Medium).background(if (warn) Amber else Color.White).padding(16.dp).semantics(true) { liveRegion = LiveRegionMode.Assertive }, Arrangement.spacedBy(12.dp),
) {
    val ink = if (warn) OnAmber else Color(0xFF161617)
    Glyph(if (warn) Icon.Alert else if (aloud) Icon.Loud else Icon.Mute, 26.dp, ink)
    // Words already twice as large do not need to be larger still.
    Text(text, color = ink, style = if (LocalDensity.current.fontScale > 1.3f) Type.title else Type.page)
}

/** Shows how to correct: the full line must meet the dashed one, the face must enter the dashed place. */
@Composable
internal fun Marks(advice: Advice?, tilt: Float?) = Canvas(Modifier.fillMaxSize()) {
    val dashes = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 6.dp.toPx()))
    if (advice == Advice.TILT && tilt != null) {
        val middle = Offset(size.width / 2, size.height * .4f)
        val half = size.width * .38f
        drawLine(Color.White, middle.copy(x = middle.x - half), middle.copy(x = middle.x + half), 3.dp.toPx(), pathEffect = dashes)
        rotate(-tilt.coerceIn(-45f, 45f), middle) { drawLine(Amber, middle.copy(x = middle.x - half), middle.copy(x = middle.x + half), 4.dp.toPx()) }
    }
    if (advice == Advice.HEAD) {
        val wide = size.width * .28f
        drawOval(Amber, Offset((size.width - wide) / 2, size.height * .2f), Size(wide, wide * 1.3f), style = Stroke(3.dp.toPx(), pathEffect = dashes))
    }
}

/** The two helps, always at the same place, away from the middle where people stand. */
@Composable
internal fun Helps(aloud: Boolean, ghost: Boolean, onGuide: () -> Unit, onGhost: () -> Unit, modifier: Modifier = Modifier, compact: Boolean = false) {
    @Composable fun Help(icon: Icon, label: String, on: Boolean, onClick: () -> Unit) {
        val ink = if (on) Color(0xFF161617) else Color.White
        Column(
            Modifier.widthIn(min = if (compact) 48.dp else 64.dp).heightIn(min = if (compact) 48.dp else 56.dp).clip(Small).background(if (on) Color.White else Color(0xB8121212)).clickable(role = Role.Button, onClick = onClick).then(if (compact) Modifier.semantics { contentDescription = label } else Modifier).padding(6.dp),
            Arrangement.spacedBy(3.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
        ) { Glyph(icon, 22.dp, ink); if (!compact) Text(label, color = ink, style = Type.tiny) }
    }
    @Composable fun Both() {
        Help(if (aloud) Icon.Loud else Icon.Mute, stringResource(if (aloud) R.string.guide else R.string.guide_silent), aloud, onGuide)
        Help(Icon.Layers, stringResource(R.string.ghost), ghost, onGhost)
    }
    if (compact) Row(modifier, Arrangement.spacedBy(8.dp)) { Both() } else Column(modifier, Arrangement.spacedBy(8.dp)) { Both() }
}

/** An earlier picture, pale, over the camera. It is only on the screen: the file never contains it. */
@Composable
internal fun GhostPicture(file: String, strength: Float, mirrored: Boolean) =
    Picture(thumbOf(file), Modifier.fillMaxSize().graphicsLayer { alpha = strength; if (mirrored) scaleX = -1f }, large = true)

/** A picture that can help to find one's place. */
data class Ghost(val file: String, val from: Origin, val name: String)
enum class Origin { SAME, BEFORE, OTHER }

@Composable
internal fun PickGhost(ghosts: List<Ghost>, chosen: String?, onClose: () -> Unit, onPick: (Ghost?) -> Unit) = Sheet(onClose) {
    Text(stringResource(R.string.ghost), Modifier.semantics { heading() }, style = Type.title)
    Quiet(stringResource(if (ghosts.isEmpty()) R.string.ghost_none else R.string.ghost_text), Modifier.padding(bottom = 6.dp))
    ghosts.forEach { ghost ->
        Item(
            stringResource(when (ghost.from) { Origin.SAME -> R.string.ghost_same; Origin.BEFORE -> R.string.ghost_before; Origin.OTHER -> R.string.ghost_other }), detail = ghost.name, onClick = { onPick(ghost) }, chevron = false,
            lead = { Picture(thumbOf(ghost.file), Modifier.size(52.dp, 66.dp).clip(Medium)) }, trail = { if (ghost.file == chosen) Glyph(Icon.Check) },
        )
        Line()
    }
    if (ghosts.isNotEmpty()) Item(
        stringResource(R.string.ghost_off), onClick = { onPick(null) }, chevron = false,
        lead = { Box(Modifier.size(52.dp, 66.dp).dashed(palette.dash, 8.dp), Alignment.Center) { Glyph(Icon.Close) } }, trail = { if (chosen == null) Glyph(Icon.Check) },
    )
}

/** Taking place on the pale picture, before anything else. */
@Composable
internal fun PlaceGhost(strength: Float, onStrength: (Float) -> Unit, onChange: () -> Unit, onDone: () -> Unit) = Column(Modifier.fillMaxSize().safeDrawingPadding()) {
    IconAction(Icon.Close, stringResource(R.string.close), onDone, Modifier.padding(start = 8.dp, top = 4.dp))
    Spacer(Modifier.weight(1f))
    Column(Modifier.padding(horizontal = 20.dp)) {
        Text(stringResource(R.string.ghost_place), Modifier.semantics { heading() }, style = Type.big)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Glyph(Icon.Eye, 22.dp)
            Range(strength, onStrength, stringResource(R.string.ghost_strength), Modifier.weight(1f), .15f..0.85f, "${(strength * 100).toInt()} %")
        }
    }
    Foot(line = false) { SideBySide({ Action(stringResource(R.string.ghost_change), onChange, it, icon = Icon.Layers, fill = palette.soft) }) { Action(stringResource(R.string.ghost_ok), onDone, it, Look.PRIMARY) } }
}
