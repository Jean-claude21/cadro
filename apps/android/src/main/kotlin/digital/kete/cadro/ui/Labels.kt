package digital.kete.cadro.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import digital.kete.cadro.R
import digital.kete.cadro.domain.Project
import digital.kete.cadro.domain.SECOND
import digital.kete.cadro.domain.Section
import digital.kete.cadro.domain.TakeKind
import digital.kete.cadro.domain.TextIssue
import digital.kete.cadro.domain.textIssue
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToLong

/** "5" or "4.5", with the separator of the language. */
fun number(ms: Long, locale: Locale): String {
    val tenths = (ms / 100.0).roundToLong()
    return if (tenths % 10 == 0L) "${tenths / 10}" else String.format(locale, "%.1f", tenths / 10.0)
}

@Composable
fun locale(): Locale = LocalConfiguration.current.locales[0]

/** The language of the texts on screen: French, or English for every other phone. */
@Composable
fun language(): String = if (locale().language == "fr") "fr" else "en"

@Composable
fun short(ms: Long): String = stringResource(R.string.seconds_short, number(ms, locale()))

@Composable
fun long(ms: Long): String = pluralStringResource(R.plurals.seconds_long, if (ms < 2 * SECOND) 1 else 2, number(ms, locale()))

fun clock(ms: Long): String = "%d:%02d".format(ms / 60_000, ms / SECOND % 60)

@Composable
fun day(at: Long): String = SimpleDateFormat(if (language() == "fr") "d MMMM" else "d MMMM", locale()).format(Date(at))

@Composable
fun date(at: Long): String = DateFormat.getDateInstance(DateFormat.SHORT, locale()).format(Date(at))

@Composable
fun kind(section: Section): String = if (section.takes.size > 1) stringResource(R.string.take_of, section.takes.indexOfFirst { it.id == section.takeId } + 1, section.takes.size) else stringResource(
    when (section.take?.kind) {
        TakeKind.FILMED -> R.string.section_filmed
        TakeKind.IMPORTED -> R.string.section_imported
        TakeKind.PICTURE -> R.string.section_picture
        null -> R.string.section_to_fill
    },
)

/** What to know about a section at a glance. */
@Composable
fun about(section: Section): String = when {
    section.take == null -> if (section.filmLast) stringResource(R.string.section_last) else section.tip.ifEmpty { stringResource(R.string.section_to_fill) }
    section.textIssue == TextIssue.TO_COMPLETE -> stringResource(R.string.section_text_todo, kind(section))
    section.text.isNotBlank() -> stringResource(R.string.section_with_text, kind(section))
    else -> kind(section)
}

@Composable
fun filled(project: Project): String = if (project.sections.isEmpty()) stringResource(R.string.filled_none) else project.filled.size.let { pluralStringResource(R.plurals.filled, it, it, project.sections.size) }
