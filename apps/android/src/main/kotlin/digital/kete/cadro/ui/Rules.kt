package digital.kete.cadro.ui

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
import digital.kete.cadro.design.Quiet
import digital.kete.cadro.design.Type
import digital.kete.cadro.domain.Brief

/** What a request imposes, in the words of the request. */
@Composable
fun Rules(brief: Brief) = Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
    val most = brief.maxSeconds
    if (most != null) Rule(stringResource(R.string.brief_length), listOf(brief.minSeconds?.let { stringResource(R.string.brief_between, it, most) } ?: stringResource(R.string.brief_most, most)))
    if (brief.say.isNotEmpty()) Rule(stringResource(R.string.brief_say), brief.say)
    if (brief.avoid.isNotEmpty()) Rule(stringResource(R.string.brief_avoid), brief.avoid)
    if (brief.tags.isNotEmpty()) Rule(stringResource(R.string.brief_tags), listOf(brief.tags.joinToString(" ")))
}

@Composable
private fun Rule(title: String, lines: List<String>) = Column(Modifier.padding(vertical = 2.dp)) {
    Quiet(title)
    lines.forEach { Text(it, style = Type.body) }
}
