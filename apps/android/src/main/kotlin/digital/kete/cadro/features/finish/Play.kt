package digital.kete.cadro.features.finish

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import digital.kete.cadro.R
import digital.kete.cadro.design.Band
import digital.kete.cadro.design.Figure
import digital.kete.cadro.design.Icon
import digital.kete.cadro.design.IconAction
import digital.kete.cadro.design.Type
import digital.kete.cadro.design.clickableQuietly
import digital.kete.cadro.domain.Timeline
import digital.kete.cadro.domain.version
import digital.kete.cadro.domain.versions
import digital.kete.cadro.media.rememberProjectPlayer
import digital.kete.cadro.ui.DarkScreen
import digital.kete.cadro.ui.Playing
import digital.kete.cadro.ui.clock
import digital.kete.cadro.ui.project

/** The whole video, made by the same code as the export. */
@Composable
fun Play(id: String, onClose: () -> Unit, onTexts: () -> Unit, onSound: () -> Unit) = DarkScreen {
    val whole = project(id).value ?: return@DarkScreen Box(Modifier.fillMaxSize().background(Color.Black))
    val versions = remember(whole) { whole.versions() }
    var chosen by rememberSaveable { mutableStateOf<String?>(null) }
    val project = remember(whole, chosen) { whole.version(chosen) }
    val timeline = remember(project) { Timeline.of(project) }
    val player = rememberProjectPlayer()
    var started by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(timeline) { player.show(timeline); if (!started) { started = true; player.play() } }
    val view = LocalView.current
    LaunchedEffect(player.playing) { view.keepScreenOn = player.playing }
    val toggle = { if (player.playing) player.pause() else player.play() }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        Playing(player, timeline)
        Box(Modifier.fillMaxSize().clickableQuietly(toggle))
        Column(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color(0x99000000), .16f to Color.Transparent, .78f to Color.Transparent, 1f to Color(0xD9000000))).safeDrawingPadding()) {
            Row(Modifier.fillMaxWidth().padding(4.dp)) {
                IconAction(Icon.Close, stringResource(R.string.close), onClose)
                Spacer(Modifier.weight(1f))
                IconAction(Icon.Text, stringResource(R.string.play_texts), onTexts)
                IconAction(Icon.Loud, stringResource(R.string.play_sound), onSound)
            }
            Spacer(Modifier.weight(1f))
            Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 12.dp)) {
                if (versions.size > 1) {
                    val at = versions.indexOfFirst { it.id == chosen }.coerceAtLeast(0)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconAction(Icon.Back, stringResource(R.string.version_before), { chosen = versions[(at + versions.size - 1) % versions.size].id; started = false })
                        Text(stringResource(R.string.version_n, at + 1, versions.size), Modifier.weight(1f), style = Type.strong, textAlign = TextAlign.Center)
                        IconAction(Icon.Chevron, stringResource(R.string.version_next), { chosen = versions[(at + 1) % versions.size].id; started = false })
                    }
                }
                if (player.failed) Text(stringResource(R.string.play_failed), style = Type.info)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(timeline.shotAt(player.positionMs)?.section?.name.orEmpty(), Modifier.weight(1f), style = Type.strong, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    IconAction(if (player.playing) Icon.Pause else Icon.Play, stringResource(if (player.playing) R.string.pause else R.string.video_play), toggle)
                    Figure(stringResource(R.string.time_of, clock(player.positionMs), clock(timeline.lengthMs)))
                }
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    Band(project.filled, height = 40.dp) { section -> timeline.shots.find { it.section.id == section.id }?.let { player.seek(it.atMs) } }
                    val part = player.positionMs / timeline.lengthMs.coerceAtLeast(1).toFloat()
                    Box(Modifier.offset(x = (maxWidth - 3.dp) * part.coerceIn(0f, 1f)).width(3.dp).height(40.dp).background(Color.White))
                }
            }
        }
    }
}
