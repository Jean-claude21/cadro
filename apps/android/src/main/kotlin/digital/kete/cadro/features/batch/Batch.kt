package digital.kete.cadro.features.batch

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import digital.kete.cadro.R
import digital.kete.cadro.design.Action
import digital.kete.cadro.design.Choice
import digital.kete.cadro.design.Figure
import digital.kete.cadro.design.Foot
import digital.kete.cadro.design.Heading
import digital.kete.cadro.design.Icon
import digital.kete.cadro.design.Item
import digital.kete.cadro.design.Line
import digital.kete.cadro.design.Look
import digital.kete.cadro.design.Medium
import digital.kete.cadro.design.Message
import digital.kete.cadro.design.Picture
import digital.kete.cadro.design.Quiet
import digital.kete.cadro.design.Toggle
import digital.kete.cadro.design.TopLine
import digital.kete.cadro.design.thumbOf
import digital.kete.cadro.domain.BatchOrder
import digital.kete.cadro.domain.batch
import digital.kete.cadro.domain.setups
import digital.kete.cadro.ui.LocalTools
import digital.kete.cadro.ui.Page
import digital.kete.cadro.ui.long
import digital.kete.cadro.ui.short

/** One session for several videos: choose them, see what comes, film. Coming back later starts from what is missing. */
@Composable
fun BatchPage(series: String?, onBack: () -> Unit, onStart: (List<String>, BatchOrder) -> Unit) {
    val tools = LocalTools.current
    val projects = remember { tools.store.projects }.collectAsStateWithLifecycle(null).value ?: return
    val open = projects.filter { project -> (series == null || project.series?.id == series) && project.sections.any { it.take == null } }.let { list -> if (series == null) list else list.sortedBy { it.createdAt } }
    // Everything is taken at first: setting one aside is rarer than filming it.
    var aside by rememberSaveable { mutableStateOf<List<String>>(emptyList()) }
    var order by rememberSaveable { mutableStateOf(BatchOrder.PLACE) }
    val chosen = open.filter { it.id !in aside }
    val jobs = batch(chosen, order)
    Page {
        TopLine(stringResource(R.string.batch), onBack, stringResource(R.string.back))
        if (open.isEmpty()) return@Page Column(Modifier.weight(1f).padding(horizontal = 20.dp), Arrangement.Center) { Message(stringResource(R.string.batch_none), stringResource(R.string.batch_none_text)) }
        LazyColumn(Modifier.weight(1f).padding(horizontal = 20.dp)) {
            item { Quiet(stringResource(R.string.batch_text), Modifier.padding(top = 4.dp, bottom = 6.dp)) }
            items(open, { it.id }) { project ->
                val left = project.sections.count { it.take == null }
                Item(
                    project.title, detail = pluralStringResource(R.plurals.batch_left, left, left),
                    lead = { Picture(project.filled.firstOrNull()?.take?.let { thumbOf(it.shownFile) }, Modifier.size(44.dp, 56.dp).clip(Medium)) },
                    trail = { Toggle(project.id !in aside, project.title, { on -> aside = if (on) aside - project.id else aside + project.id }) },
                )
                Line()
            }
            if (jobs.isNotEmpty()) {
                item {
                    Heading(stringResource(R.string.batch_order))
                    Choice(listOf(BatchOrder.PLACE to stringResource(R.string.batch_place), BatchOrder.VIDEO to stringResource(R.string.batch_video)), order, { order = it }, Modifier.padding(vertical = 6.dp))
                    val times = setups(jobs)
                    Quiet(pluralStringResource(R.plurals.batch_setups, times, times))
                }
                itemsIndexed(jobs, { _, job -> job.section.id }) { i, job ->
                    Item(
                        job.section.name, Modifier.animateItem(), detail = listOf(job.section.place.trim(), job.project.title).filter { it.isNotEmpty() }.joinToString(", "),
                        lead = { Figure("${i + 1}") }, trail = { Figure(short(job.section.plannedMs)) }, minHeight = 54.dp,
                    )
                }
            }
        }
        Foot {
            if (jobs.isNotEmpty()) Quiet(stringResource(R.string.summary, pluralStringResource(R.plurals.sections_count, jobs.size, jobs.size), long(jobs.sumOf { it.section.plannedMs })))
            Action(stringResource(R.string.batch_start), { onStart(chosen.map { it.id }, order) }, Modifier.fillMaxWidth(), Look.PRIMARY, Icon.Camera, jobs.isNotEmpty())
        }
    }
}
