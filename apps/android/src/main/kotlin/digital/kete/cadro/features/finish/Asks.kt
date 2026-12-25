package digital.kete.cadro.features.finish

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import digital.kete.cadro.R
import digital.kete.cadro.design.Action
import digital.kete.cadro.design.Field
import digital.kete.cadro.design.Foot
import digital.kete.cadro.design.Heading
import digital.kete.cadro.design.Icon
import digital.kete.cadro.design.IconAction
import digital.kete.cadro.design.Item
import digital.kete.cadro.design.Line
import digital.kete.cadro.design.Look
import digital.kete.cadro.design.Message
import digital.kete.cadro.design.Toggle
import digital.kete.cadro.design.TopLine
import digital.kete.cadro.domain.Edit
import digital.kete.cadro.ui.LocalTools
import digital.kete.cadro.ui.Page
import digital.kete.cadro.ui.date
import digital.kete.cadro.ui.edit
import digital.kete.cadro.ui.project
import digital.kete.cadro.ui.short

/** What the client wants changed, and every file that was made. */
@Composable
fun Asks(id: String, onBack: () -> Unit) {
    val tools = LocalTools.current
    val context = LocalContext.current
    val project = project(id).value ?: return
    var draft by rememberSaveable { mutableStateOf("") }
    Page(Modifier.imePadding()) {
        TopLine(stringResource(R.string.asks), onBack, stringResource(R.string.back))
        if (project.asks.isEmpty() && project.history.isEmpty()) Column(Modifier.weight(1f).padding(horizontal = 20.dp), Arrangement.Center) { Message(stringResource(R.string.asks_empty), stringResource(R.string.asks_empty_text)) }
        else LazyColumn(Modifier.weight(1f).padding(horizontal = 20.dp)) {
            items(project.asks.sortedBy { it.done }, { it.id }) { ask ->
                Column(Modifier.animateItem()) {
                    Item(ask.text, bold = !ask.done, detail = if (ask.done) stringResource(R.string.asks_done) else null, trail = {
                        Toggle(ask.done, stringResource(R.string.asks_mark, ask.text), { tools.edit(id, Edit.CheckAsk(ask.id, it)) })
                        IconAction(Icon.Trash, stringResource(R.string.asks_remove, ask.text), { tools.edit(id, Edit.RemoveAsk(ask.id)) })
                    })
                    Line()
                }
            }
            if (project.history.isNotEmpty()) item("files") { Heading(stringResource(R.string.deliveries)) }
            items(project.history, { "${it.uri} ${it.at}" }) { made ->
                Item(stringResource(R.string.delivery_on, made.delivery, date(made.at)), detail = listOf(made.name, short(made.lengthMs)).filter { it.isNotEmpty() }.joinToString(", "), onClick = { context.open(made.uri) })
                Line()
            }
        }
        Foot {
            Field(draft, { draft = it }, stringResource(R.string.asks_new), hint = stringResource(R.string.asks_hint), maxLength = 4_000, lines = 3)
            Action(stringResource(R.string.asks_add), { tools.edit(id, Edit.AddAsks(draft.lines().map { it.trim().trimStart('-', '*', '•', ' ') })); draft = "" }, Modifier.fillMaxWidth(), Look.PRIMARY, enabled = draft.isNotBlank())
        }
    }
}
