package digital.kete.cadro.features.prepare

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import digital.kete.cadro.R
import android.content.ClipboardManager
import android.content.Intent
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import digital.kete.cadro.design.Action
import digital.kete.cadro.design.Choice
import digital.kete.cadro.design.Field
import digital.kete.cadro.design.Figure
import digital.kete.cadro.design.Foot
import digital.kete.cadro.design.Heading
import digital.kete.cadro.design.Icon
import digital.kete.cadro.design.Item
import digital.kete.cadro.design.Line
import digital.kete.cadro.design.Look
import digital.kete.cadro.design.Quiet
import digital.kete.cadro.design.TopLine
import digital.kete.cadro.design.Type
import digital.kete.cadro.design.palette
import digital.kete.cadro.domain.Plan
import digital.kete.cadro.domain.Section
import digital.kete.cadro.domain.looksLikeRequest
import digital.kete.cadro.domain.readBrief
import digital.kete.cadro.domain.readPlan
import digital.kete.cadro.ui.Page
import digital.kete.cadro.ui.Rules
import digital.kete.cadro.ui.long
import digital.kete.cadro.ui.short

private const val MOST = 12_000

/** A text becomes a video: what was understood is shown before anything is created. [given] comes from another app. */
@Composable
fun Import(given: String, onBack: () -> Unit, onCreate: (Plan) -> Unit) {
    val context = LocalContext.current
    var text by rememberSaveable { mutableStateOf("") }
    /** Null while Cadro decides by itself. */
    var request by rememberSaveable { mutableStateOf<Boolean?>(null) }
    /** The request sent to an assistant: its answer replaces the text, not the rules. */
    var asked by rememberSaveable { mutableStateOf("") }
    var title by rememberSaveable { mutableStateOf<String?>(null) }
    fun put(new: String) { text = new.take(MOST); title = null; request = null }
    LaunchedEffect(given) { if (given.isNotBlank()) put(given) }
    val isRequest = request ?: remember(text) { looksLikeRequest(text) }
    val plan = remember(text, isRequest, asked) {
        val read = if (isRequest) readBrief(text) else readPlan(text)
        if (read.brief == null && asked.isNotEmpty() && asked != text) read.copy(brief = readBrief(asked).brief) else read
    }
    Page(Modifier.imePadding()) {
        TopLine(stringResource(R.string.import_title), onBack, stringResource(R.string.back))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp, 4.dp)) {
            Field(text, { text = it; request = null }, stringResource(R.string.import_text), hint = stringResource(R.string.import_hint), maxLength = MOST, lines = if (plan.sections.isEmpty()) 6 else 3)
            Action(stringResource(R.string.import_paste), {
                context.getSystemService(ClipboardManager::class.java).primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()?.takeIf { it.isNotBlank() }?.let(::put)
            }, Modifier.fillMaxWidth().padding(top = 10.dp), if (text.isBlank()) Look.PRIMARY else Look.PLAIN, Icon.Copy)
            if (text.isNotBlank()) {
                Choice(listOf(false to stringResource(R.string.import_plan), true to stringResource(R.string.import_request)), isRequest, { request = it }, Modifier.padding(top = 14.dp))
                val question = stringResource(if (isRequest) R.string.import_question_request else R.string.import_question)
                Item(stringResource(R.string.import_ask), detail = stringResource(R.string.import_ask_text), icon = Icon.Share, onClick = {
                    if (isRequest) asked = text
                    context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, question + "\n\n" + text), null))
                })
            }
            if (plan.sections.isNotEmpty()) {
                Heading(stringResource(R.string.import_understood))
                Quiet(stringResource(R.string.summary, pluralStringResource(R.plurals.sections_count, plan.sections.size, plan.sections.size), long(plan.sections.sumOf { it.plannedMs })))
                Field(title ?: plan.title, { title = it }, stringResource(R.string.options_name), Modifier.padding(top = 10.dp, bottom = 6.dp), maxLength = 80)
                plan.sections.forEachIndexed { i, section -> if (i > 0) Line(); Understood(i + 1, section) }
                plan.brief?.let { Heading(stringResource(R.string.brief)); Rules(it) }
            } else if (text.isNotBlank()) Quiet(stringResource(R.string.import_nothing), Modifier.padding(top = 14.dp))
        }
        if (plan.sections.isNotEmpty()) Foot { Action(stringResource(R.string.import_create), { onCreate(title?.let { plan.copy(title = it) } ?: plan) }, Modifier.fillMaxWidth(), Look.PRIMARY) }
    }
}

@Composable
private fun Understood(number: Int, section: Section) = Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), Arrangement.spacedBy(13.dp), Alignment.Top) {
    Figure("$number", Modifier.width(22.dp), palette.text3)
    Column(Modifier.weight(1f)) {
        Text(section.name, style = Type.strong)
        if (section.tip.isNotEmpty()) Quiet(section.tip)
        if (section.script.isNotEmpty()) Quiet(stringResource(R.string.import_said, section.script))
        if (section.text.isNotEmpty()) Quiet(stringResource(R.string.import_shown, section.text))
        if (section.place.isNotEmpty()) Quiet(section.place)
    }
    Figure(short(section.plannedMs))
}
