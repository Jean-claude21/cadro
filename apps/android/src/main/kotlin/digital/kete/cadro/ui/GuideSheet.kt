package digital.kete.cadro.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import digital.kete.cadro.R
import digital.kete.cadro.design.Action
import digital.kete.cadro.design.Choice
import digital.kete.cadro.design.Icon
import digital.kete.cadro.design.Item
import digital.kete.cadro.design.Line
import digital.kete.cadro.design.Look
import digital.kete.cadro.design.Sheet
import digital.kete.cadro.design.Tag
import digital.kete.cadro.design.Toggle
import digital.kete.cadro.design.Type
import digital.kete.cadro.domain.SECOND
import digital.kete.cadro.storage.Settings
import kotlinx.coroutines.launch

/** Says an example with the phone's voice. [failed] once it is known that this phone has none without network. */
class Example(val failed: Boolean, val play: () -> Unit)

@Composable
fun rememberExample(): Example {
    val tools = LocalTools.current
    val language = language()
    val text = stringResource(R.string.guide_example)
    val scope = rememberCoroutineScope()
    var failed by remember { mutableStateOf(false) }
    DisposableEffect(Unit) { onDispose { tools.speaker.hush() } }
    return Example(failed) { scope.launch { failed = !tools.speaker.say(text, language) } }
}

/** Everything about the guide in one place, opened from the camera or from the settings. */
@Composable
fun GuideSheet(onClose: () -> Unit) = Sheet(onClose) {
    val tools = LocalTools.current
    val s = tools.settings.settings.collectAsStateWithLifecycle(null).value ?: return@Sheet
    val example = rememberExample()
    fun change(how: (Settings) -> Settings) { tools.scope.launch { tools.settings.change(how) } }
    @Composable fun Turn(title: Int, detail: Int, on: Boolean, how: Settings.(Boolean) -> Settings) = stringResource(title).let { label ->
        Item(label, detail = stringResource(detail), trail = { Toggle(on, label, { change { s -> s.how(it) } }) })
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.guide), Modifier.weight(1f).semantics { heading() }, style = Type.title)
        Action(stringResource(R.string.guide_listen), example.play, look = Look.SMALL, icon = Icon.Play)
    }
    if (example.failed) Tag(stringResource(R.string.guide_no_voice), warn = true)
    Turn(R.string.guide_aloud, R.string.guide_aloud_text, s.guide) { copy(guide = it, guideAsked = true) }
    Line()
    Turn(R.string.guide_hints, R.string.guide_hints_text, s.hints) { copy(hints = it) }
    Line()
    Turn(R.string.guide_check, R.string.guide_check_text, s.check) { copy(check = it) }
    Line()
    Turn(R.string.guide_gaze, R.string.guide_gaze_text, s.gaze) { copy(gaze = it) }
    Line()
    Turn(R.string.guide_prompter, R.string.guide_prompter_text, s.prompter) { copy(prompter = it) }
    Line()
    Turn(R.string.guide_chain, R.string.guide_chain_text, s.chain) { copy(chain = it) }
    if (s.chain) {
        Text(stringResource(R.string.guide_gap), Modifier.padding(top = 4.dp, bottom = 8.dp), style = Type.strong)
        Choice(listOf(5, 10, 20, 40).map { it to short(it * SECOND) }, s.gap, { change { s -> s.copy(gap = it) } })
    }
    Action(stringResource(R.string.done), onClose, Modifier.fillMaxWidth().padding(top = 16.dp), Look.PRIMARY)
}
