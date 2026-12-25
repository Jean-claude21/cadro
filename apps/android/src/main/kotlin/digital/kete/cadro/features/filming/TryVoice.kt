package digital.kete.cadro.features.filming

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import digital.kete.cadro.R
import digital.kete.cadro.ui.DarkScreen
import digital.kete.cadro.design.Action
import digital.kete.cadro.design.Foot
import digital.kete.cadro.design.Glyph
import digital.kete.cadro.design.Icon
import digital.kete.cadro.design.Line
import digital.kete.cadro.design.Look
import digital.kete.cadro.design.Quiet
import digital.kete.cadro.design.TopLine
import digital.kete.cadro.design.Type
import digital.kete.cadro.design.palette
import digital.kete.cadro.domain.voice.Order
import digital.kete.cadro.domain.voice.Phrases
import digital.kete.cadro.ui.LocalTools
import digital.kete.cadro.ui.Page
import digital.kete.cadro.ui.language
import digital.kete.cadro.voice.Listening

/** The five orders, ticked as they are heard, from where the person will really stand. */
@Composable
fun TryVoice(onLeave: () -> Unit, onStart: () -> Unit, onTouch: () -> Unit) = DarkScreen {
    val tools = LocalTools.current
    val language = language()
    val phrases = remember(language) { Phrases.of(language) }
    val state by tools.voice.state.collectAsStateWithLifecycle()
    val heard = remember { mutableStateMapOf<String, Boolean>() }
    LifecycleStartEffect(language) { tools.voice.start(language); onStopOrDispose { tools.voice.stop() } }
    LaunchedEffect(Unit) { tools.voice.orders.collect { heard[if (it.seconds != null) TIMED else it.order.name] = true } }
    val lines = listOf(
        TIMED to phrases.film(5).replace(phrases.film(5).split(" ")[1], "5") to R.string.try_your_pick,
        Order.FILM.name to phrases.film to R.string.try_planned,
        Order.NEXT.name to phrases.word(Order.NEXT) to R.string.try_next,
        Order.AGAIN.name to phrases.word(Order.AGAIN) to R.string.try_again,
        Order.CONTINUE.name to phrases.word(Order.CONTINUE) to R.string.try_continue,
    )
    Page {
        TopLine("", onLeave, stringResource(R.string.close), Icon.Close)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), Arrangement.Center) {
            Text(stringResource(R.string.try_title), Modifier.padding(bottom = 16.dp), style = Type.big)
            lines.forEachIndexed { i, (what, meaning) ->
                if (i > 0) Line()
                val done = heard[what.first] == true
                Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                    Glyph(if (done) Icon.Check else Icon.Mic, 22.dp, if (done) Color.White else palette.text3)
                    Text(stringResource(R.string.quote, what.second), Modifier.weight(1f), style = Type.info.copy(fontWeight = Type.strong.fontWeight))
                    Quiet(stringResource(meaning))
                }
            }
            Quiet(stringResource(when (state) { Listening.ON -> R.string.try_listening; Listening.FAILED -> R.string.try_failed; else -> R.string.try_starting }), Modifier.padding(top = 16.dp))
        }
        Foot(Modifier.background(palette.panel), line = false) {
            Action(stringResource(R.string.try_start), onStart, Modifier.fillMaxWidth(), Look.PRIMARY)
            Action(stringResource(R.string.try_touch), onTouch, Modifier.fillMaxWidth(), Look.GHOST)
        }
    }
}

private const val TIMED = "timed"
