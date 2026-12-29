package digital.kete.cadro.features.video

import android.provider.Settings.Global
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import digital.kete.cadro.R
import digital.kete.cadro.design.Chips
import digital.kete.cadro.design.Choice
import digital.kete.cadro.design.Heading
import digital.kete.cadro.design.Icon
import digital.kete.cadro.design.IconAction
import digital.kete.cadro.design.Line
import digital.kete.cadro.design.Medium
import digital.kete.cadro.design.Pick
import digital.kete.cadro.design.Picture
import digital.kete.cadro.design.Quiet
import digital.kete.cadro.design.Stepper
import digital.kete.cadro.design.TopLine
import digital.kete.cadro.design.clickableQuietly
import digital.kete.cadro.design.framed
import digital.kete.cadro.design.thumbOf
import digital.kete.cadro.domain.Direction
import digital.kete.cadro.domain.Edit
import digital.kete.cadro.domain.Family
import digital.kete.cadro.domain.Pace
import digital.kete.cadro.domain.Passage
import digital.kete.cadro.domain.Project
import digital.kete.cadro.domain.Timeline
import digital.kete.cadro.domain.Transition
import digital.kete.cadro.domain.around
import digital.kete.cadro.domain.passageTo
import digital.kete.cadro.media.ProjectPicture
import digital.kete.cadro.media.rememberProjectPlayer
import digital.kete.cadro.ui.LocalTools
import digital.kete.cadro.ui.Page
import digital.kete.cadro.ui.edit
import digital.kete.cadro.ui.project
import digital.kete.cadro.ui.short

/** What happens between the sections: everywhere, or at one passage. Each choice plays on the person's own pictures. */
@Composable
fun Transitions(id: String, section: String?, onBack: () -> Unit) {
    val tools = LocalTools.current
    val project = project(id).value ?: return
    var where by rememberSaveable { mutableStateOf(section) }
    val passages = project.sections.zipWithNext()
    val chosen = passages.firstOrNull { it.second.id == where }?.second
    val now = if (chosen == null) Passage(project.transition, project.pace) else project.passageTo(chosen)
    fun set(passage: Passage) = tools.edit(id, Edit.SetPassage(passage, chosen?.id))
    Page {
        TopLine(stringResource(R.string.transition), onBack, stringResource(R.string.back))
        Preview(project, chosen?.id, now)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            if (passages.size > 1) {
                Chips(
                    listOf<Pair<String?, String>>(null to stringResource(R.string.transition_everywhere)) + passages.mapIndexed { i, (_, after) -> after.id to stringResource(R.string.transition_passage, i + 1, i + 2) },
                    chosen?.id, { where = it }, Modifier.padding(top = 10.dp),
                )
                if (chosen == null && project.sections.any { it.arrival != null }) Quiet(stringResource(R.string.transition_replaces), Modifier.padding(top = 6.dp))
            }
            Family.entries.forEach { family ->
                Heading(stringResource(when (family) { Family.SIMPLE -> R.string.transition_simple; Family.MOVE -> R.string.transition_move; Family.SHAPE -> R.string.transition_shape; Family.MOOD -> R.string.transition_mood }))
                Transition.entries.filter { it.family == family }.forEachIndexed { i, kind ->
                    if (i > 0) Line()
                    Pick(now.kind == kind, name(kind), stringResource(about(kind))) { set(now.copy(kind = kind)) }
                    if (now.kind == kind && kind != Transition.CUT) Settings(now, ::set)
                }
            }
        }
    }
}

@Composable
private fun Settings(now: Passage, onChange: (Passage) -> Unit) = Column(Modifier.padding(bottom = 14.dp), Arrangement.spacedBy(10.dp)) {
    val pace = now.pace
    fun lasting(ms: Long) = onChange(now.copy(pace = pace.copy(ms = ms.coerceIn(Pace.SHORTEST, Pace.LONGEST))))
    val tenth = (pace.ms + Pace.STEP / 2) / Pace.STEP * Pace.STEP
    Stepper(
        short(tenth), stringResource(R.string.transition_shorter), stringResource(R.string.transition_longer),
        if (tenth > Pace.SHORTEST) ({ lasting(tenth - Pace.STEP) }) else null, if (tenth < Pace.LONGEST) ({ lasting(tenth + Pace.STEP) }) else null,
    )
    if (now.kind.forceful) Choice(
        listOf(50 to stringResource(R.string.transition_soft), 100 to stringResource(R.string.transition_plain), 150 to stringResource(R.string.transition_strong)),
        pace.strength, { onChange(now.copy(pace = pace.copy(strength = it))) },
    )
    if (now.kind.directed) Choice(
        listOf(Direction.LEFT to stringResource(R.string.transition_left), Direction.RIGHT to stringResource(R.string.transition_right), Direction.UP to stringResource(R.string.transition_up), Direction.DOWN to stringResource(R.string.transition_down)),
        pace.direction, { onChange(now.copy(pace = pace.copy(direction = it))) },
    )
}

/** Plays the passage once at each choice, and again when it is touched. */
@Composable
private fun Preview(project: Project, section: String?, now: Passage) {
    val near = remember(project, section) { (section ?: project.filled.getOrNull(1)?.id)?.let { project.around(it) } }
        ?: return Quiet(stringResource(R.string.transition_nothing), Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
    val context = LocalContext.current
    // Somebody who asked for less movement chooses when it moves.
    val calm = remember { Global.getFloat(context.contentResolver, Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
    val timeline = remember(near) { Timeline.of(near) }
    val player = rememberProjectPlayer(quiet = true)
    var seen by remember { mutableStateOf<Passage?>(null) }
    LaunchedEffect(timeline) {
        player.show(timeline, 0)
        if (!calm || seen != null && seen != now) player.play()
        seen = now
    }
    Box(Modifier.fillMaxWidth().padding(horizontal = 20.dp), Alignment.Center) {
        Box(Modifier.framed(project.format, minOf(260, LocalConfiguration.current.screenHeightDp * 34 / 100).dp).clip(Medium).background(Color.Black).clickableQuietly { player.seek(0); player.play() }) {
            ProjectPicture(player, inPage = true) { Picture(near.filled.first().take?.let { thumbOf(it.shownFile) }, Modifier.fillMaxSize()) }
            IconAction(Icon.Play, stringResource(R.string.transition_again), { player.seek(0); player.play() }, Modifier.align(Alignment.BottomEnd).padding(8.dp), dark = true)
        }
    }
}

@Composable
internal fun name(kind: Transition) = stringResource(when (kind) {
    Transition.CUT -> R.string.transition_cut
    Transition.FADE -> R.string.transition_fade
    Transition.FLASH -> R.string.transition_flash
    Transition.CROSSFADE -> R.string.transition_crossfade
    Transition.ZOOM -> R.string.transition_zoom
    Transition.WHIP -> R.string.transition_whip
    Transition.SLIDE -> R.string.transition_slide
    Transition.SPIN -> R.string.transition_spin
    Transition.IRIS -> R.string.transition_iris
    Transition.SPLIT -> R.string.transition_split
    Transition.WIPE -> R.string.transition_wipe
    Transition.BLUR -> R.string.transition_blur
    Transition.LEAK -> R.string.transition_leak
    Transition.BURN -> R.string.transition_burn
    Transition.GLITCH -> R.string.transition_glitch
})

private fun about(kind: Transition) = when (kind) {
    Transition.CUT -> R.string.transition_cut_text
    Transition.FADE -> R.string.transition_fade_text
    Transition.FLASH -> R.string.transition_flash_text
    Transition.CROSSFADE -> R.string.transition_crossfade_text
    Transition.ZOOM -> R.string.transition_zoom_text
    Transition.WHIP -> R.string.transition_whip_text
    Transition.SLIDE -> R.string.transition_slide_text
    Transition.SPIN -> R.string.transition_spin_text
    Transition.IRIS -> R.string.transition_iris_text
    Transition.SPLIT -> R.string.transition_split_text
    Transition.WIPE -> R.string.transition_wipe_text
    Transition.BLUR -> R.string.transition_blur_text
    Transition.LEAK -> R.string.transition_leak_text
    Transition.BURN -> R.string.transition_burn_text
    Transition.GLITCH -> R.string.transition_glitch_text
}
