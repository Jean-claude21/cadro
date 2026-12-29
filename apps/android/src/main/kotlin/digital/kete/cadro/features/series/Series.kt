package digital.kete.cadro.features.series

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import digital.kete.cadro.R
import digital.kete.cadro.design.Action
import digital.kete.cadro.design.Field
import digital.kete.cadro.design.Figure
import digital.kete.cadro.design.Foot
import digital.kete.cadro.design.Glyph
import digital.kete.cadro.design.Icon
import digital.kete.cadro.design.Item
import digital.kete.cadro.design.Line
import digital.kete.cadro.design.Look
import digital.kete.cadro.design.Medium
import digital.kete.cadro.design.Page
import digital.kete.cadro.design.Picture
import digital.kete.cadro.design.Quiet
import digital.kete.cadro.design.TopLine
import digital.kete.cadro.design.thumbOf
import digital.kete.cadro.domain.Entry
import digital.kete.cadro.domain.MOST_IN_SERIES
import digital.kete.cadro.domain.Project
import digital.kete.cadro.domain.SECOND
import digital.kete.cadro.domain.Template
import digital.kete.cadro.domain.entries
import digital.kete.cadro.domain.namesIn
import digital.kete.cadro.domain.seriesOf
import digital.kete.cadro.exports.ExportState
import digital.kete.cadro.ui.LocalTools
import digital.kete.cadro.ui.date
import digital.kete.cadro.ui.filled
import digital.kete.cadro.ui.language
import digital.kete.cadro.ui.long
import kotlinx.coroutines.launch

/** One name per line, and each name becomes a video made from the same template. */
@Composable
fun NewSeries(templateId: String, short: Boolean, onBack: () -> Unit, onMade: (String) -> Unit) {
    val tools = LocalTools.current
    val language = language()
    val mine by remember { tools.store.templates }.collectAsStateWithLifecycle(null)
    val template = Template.shipped.find { it.id == templateId } ?: mine?.find { it.id == templateId } ?: return
    var name by rememberSaveable { mutableStateOf(template.name.of(language)) }
    var text by rememberSaveable { mutableStateOf("") }
    var making by rememberSaveable { mutableStateOf(false) }
    val list = remember(text) { namesIn(text) }
    val count = list.names.size
    Page {
        TopLine(stringResource(R.string.series_new), onBack, stringResource(R.string.back))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), Arrangement.spacedBy(16.dp)) {
            Field(text, { text = it }, stringResource(R.string.series_names), hint = stringResource(R.string.series_names_hint), maxLength = 4_000, lines = 6)
            Quiet(stringResource(R.string.series_slot))
            Field(name, { name = it }, stringResource(R.string.series_name), maxLength = 80)
        }
        Foot {
            if (count > 0) Quiet(stringResource(R.string.series_to_film, pluralStringResource(R.plurals.videos_count, count, count), long(count * template.seconds(short) * SECOND)), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            if (list.repeated > 0) Quiet(pluralStringResource(R.plurals.series_repeated, list.repeated, list.repeated))
            if (list.beyond > 0) Quiet(pluralStringResource(R.plurals.series_beyond, list.beyond, MOST_IN_SERIES, list.beyond))
            Action(if (count == 0) stringResource(R.string.series_create_none) else pluralStringResource(R.plurals.series_create, count, count), {
                making = true
                tools.scope.launch {
                    val made = seriesOf(list.names, name.trim(), System.currentTimeMillis()) { tools.store.start(template, short, language) }
                    made.forEach { tools.store.add(it) }
                    onMade(made.first().series!!.id)
                }
            }, Modifier.fillMaxWidth(), Look.PRIMARY, enabled = count > 0 && name.isNotBlank() && !making)
        }
    }
}

/** Where a series stands, and the one thing to do next. */
@Composable
fun SeriesPage(id: String, onBack: () -> Unit, onOpen: (String) -> Unit, onFilm: () -> Unit) {
    val tools = LocalTools.current
    val projects = remember { tools.store.projects }.collectAsStateWithLifecycle(null).value ?: return
    val state by tools.exports.state.collectAsStateWithLifecycle()
    val missed by tools.exports.missed.collectAsStateWithLifecycle()
    val series = entries(projects.filter { it.series?.id == id }).firstOrNull() as? Entry.Many
    val running = state as? ExportState.Running
    val queue = running?.queue?.takeIf { asked -> series != null && asked.ids.any { each -> series.projects.any { it.id == each } } }
    Page {
        TopLine(series?.series?.name ?: stringResource(R.string.series), onBack, stringResource(R.string.back))
        if (series == null) return@Page Column(Modifier.weight(1f).padding(horizontal = 20.dp), Arrangement.Center) { Quiet(stringResource(R.string.series_empty)) }
        LazyColumn(Modifier.weight(1f).padding(horizontal = 20.dp)) {
            item { Quiet(pluralStringResource(R.plurals.series_done, series.done, series.done, series.projects.size), Modifier.padding(top = 4.dp, bottom = 6.dp)) }
            items(series.projects, { it.id }) { project ->
                Item(
                    project.title, detail = standing(project, project.id in missed, queue != null && project.id in queue.ids.drop(queue.over + 1)),
                    lead = { Picture(project.filled.firstOrNull()?.take?.let { thumbOf(it.shownFile) }, Modifier.size(44.dp, 56.dp).clip(Medium)) },
                    trail = { if (queue != null && running.projectId == project.id) Figure(stringResource(R.string.percent, running.percent)) else Glyph(Icon.Chevron, 18.dp) },
                    onClick = { onOpen(project.id) },
                )
                Line()
            }
        }
        Foot {
            if (queue != null) {
                Quiet(stringResource(R.string.exporting_n, queue.over + 1, queue.ids.size), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                Action(stringResource(R.string.exporting_cancel), tools.exports::cancel, Modifier.fillMaxWidth())
            } else {
                val left = series.projects.sumOf { project -> project.sections.count { it.take == null } }
                val ready = series.toExport
                if (left > 0) Action(stringResource(R.string.series_film), onFilm, Modifier.fillMaxWidth(), Look.PRIMARY, Icon.Camera)
                if (ready.isNotEmpty()) Action(pluralStringResource(R.plurals.series_export, ready.size, ready.size), { tools.exports.startAll(ready) }, Modifier.fillMaxWidth(), if (left > 0) Look.PLAIN else Look.PRIMARY, Icon.Share, running == null)
            }
        }
    }
}

@Composable
private fun standing(project: Project, missed: Boolean, waiting: Boolean): String = when {
    missed -> stringResource(R.string.series_missed)
    waiting -> stringResource(R.string.series_waiting)
    project.export != null -> stringResource(R.string.home_exported, date(project.export!!.at))
    project.isComplete -> stringResource(R.string.home_complete)
    else -> filled(project)
}
