package digital.kete.cadro.features.templates

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import digital.kete.cadro.R
import digital.kete.cadro.design.Action
import digital.kete.cadro.design.Ask
import digital.kete.cadro.design.Choice
import digital.kete.cadro.design.Figure
import digital.kete.cadro.design.Foot
import digital.kete.cadro.design.Heading
import digital.kete.cadro.design.Icon
import digital.kete.cadro.design.IconAction
import digital.kete.cadro.design.Item
import digital.kete.cadro.design.Line
import digital.kete.cadro.design.Look
import digital.kete.cadro.design.Quiet
import digital.kete.cadro.design.Rhythm
import digital.kete.cadro.design.Sheet
import digital.kete.cadro.design.Tag
import digital.kete.cadro.design.TopLine
import digital.kete.cadro.design.Type
import digital.kete.cadro.design.palette
import digital.kete.cadro.domain.SECOND
import digital.kete.cadro.domain.Template
import digital.kete.cadro.ui.LocalTools
import digital.kete.cadro.ui.Page
import digital.kete.cadro.ui.language
import digital.kete.cadro.ui.short
import kotlinx.coroutines.launch

@Composable
fun Templates(onOpen: (String) -> Unit) {
    val tools = LocalTools.current
    val mine by remember { tools.store.templates }.collectAsStateWithLifecycle(emptyList())
    val context = LocalContext.current
    var refused by rememberSaveable { mutableStateOf(false) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) tools.scope.launch {
            val template = templateIn(context, uri)
            refused = template == null
            if (template != null) { tools.store.save(template); onOpen(template.id) }
        }
    }
    Column(Modifier.fillMaxSize()) {
        TopLine(stringResource(R.string.templates_title)) { IconAction(Icon.Plus, stringResource(R.string.template_open), { pick.launch(arrayOf("*/*")) }) }
        if (refused) Tag(stringResource(R.string.template_refused), warn = true, icon = Icon.Alert, modifier = Modifier.padding(20.dp, 6.dp))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp, 8.dp)) {
            if (mine.isNotEmpty()) {
                Heading(stringResource(R.string.templates_mine), first = true)
                Rows(mine, onOpen)
            }
            Heading(stringResource(R.string.templates_guides), first = mine.isEmpty())
            Rows(Template.shipped, onOpen)
        }
    }
}

@Composable
private fun ColumnScope.Rows(list: List<Template>, onOpen: (String) -> Unit) = list.forEachIndexed { i, template ->
    if (i > 0) Line()
    Column(Modifier.fillMaxWidth().clickable(role = Role.Button) { onOpen(template.id) }.padding(vertical = 13.dp), Arrangement.spacedBy(8.dp)) {
        // With large text, the times go below the name instead of cutting it.
        FlowRow(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
            Text(template.name.of(language()), Modifier.padding(end = 12.dp), style = Type.strong)
            Figure(
                if (template.hasShort) stringResource(R.string.template_two_lengths, "${template.seconds(true)}", "${template.seconds(false)}") else short(template.seconds(false) * SECOND),
                color = palette.text2,
            )
        }
        Rhythm(template.steps.map { it.seconds })
    }
}

@Composable
fun TemplatePage(id: String, onBack: () -> Unit, onSeries: (Boolean) -> Unit, onUse: (Template, Boolean) -> Unit) {
    val tools = LocalTools.current
    val mine by remember { tools.store.templates }.collectAsStateWithLifecycle(null)
    val template = Template.shipped.find { it.id == id } ?: mine?.find { it.id == id } ?: return
    var short by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    var sharing by rememberSaveable { mutableStateOf(false) }
    val linked by tools.link.linked.collectAsStateWithLifecycle()
    val steps = template.steps(short)
    val language = language()
    val context = LocalContext.current
    Page {
        TopLine(template.name.of(language), onBack, stringResource(R.string.back)) {
            if (template.mine) IconAction(Icon.Share, stringResource(R.string.template_share), { if (linked == null) share(context, template, template.name.of(language)) else sharing = true })
            if (template.mine) IconAction(Icon.Trash, stringResource(R.string.template_delete), { deleting = true })
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp, 8.dp)) {
            if (template.hasShort) Choice(
                listOf(true to stringResource(R.string.template_short, "${template.seconds(true)}"), false to stringResource(R.string.template_full, "${template.seconds(false)}")), short, { short = it },
            )
            Rhythm(steps.map { it.second }, Modifier.padding(top = 14.dp, bottom = 8.dp), 32.dp)
            Quiet(pluralStringResource(R.plurals.template_steps, steps.size, steps.size), Modifier.padding(bottom = 12.dp))
            steps.forEachIndexed { i, (step, seconds) ->
                if (i > 0) Line()
                Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), Arrangement.spacedBy(13.dp), Alignment.CenterVertically) {
                    Figure("${i + 1}", Modifier.width(18.dp), palette.text3)
                    Column(Modifier.weight(1f)) {
                        Text(step.name.of(language), style = Type.strong)
                        step.tip.of(language).takeIf { it.isNotEmpty() }?.let { Quiet(it) }
                        if (step.pictureFits) Tag(stringResource(R.string.template_picture_fits), icon = Icon.Photo, modifier = Modifier.padding(top = 5.dp))
                    }
                    Figure(short(seconds * SECOND))
                }
            }
        }
        Foot {
            Action(stringResource(R.string.template_use), { onUse(template, short) }, Modifier.fillMaxWidth(), Look.PRIMARY)
            Action(stringResource(R.string.series_several), { onSeries(short) }, Modifier.fillMaxWidth(), icon = Icon.Layers)
        }
    }
    if (sharing) Sheet({ sharing = false }) {
        Text(stringResource(R.string.template_share), Modifier.padding(bottom = 6.dp), style = Type.title)
        Item(stringResource(R.string.template_link), detail = stringResource(R.string.template_link_text), icon = Icon.Share, onClick = { sharing = false; tools.scope.launch { shareLink(context, tools.link, template, template.name.of(language)) } }, minHeight = 70.dp)
        Line()
        Item(stringResource(R.string.template_as_file), detail = stringResource(R.string.template_as_file_text), icon = Icon.Layers, onClick = { sharing = false; share(context, template, template.name.of(language)) }, minHeight = 70.dp)
    }
    if (deleting) Ask(stringResource(R.string.template_delete_title, template.name.of(language)), stringResource(R.string.template_delete_text), { deleting = false }) {
        Action(stringResource(R.string.keep), { deleting = false }, Modifier.fillMaxWidth())
        Action(stringResource(R.string.delete), { deleting = false; onBack(); tools.scope.launch { tools.store.deleteTemplate(id) } }, Modifier.fillMaxWidth(), Look.BAD)
    }
}
