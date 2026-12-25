package digital.kete.cadro.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import digital.kete.cadro.R
import digital.kete.cadro.design.Stepper
import digital.kete.cadro.domain.Edit
import digital.kete.cadro.domain.SECOND
import digital.kete.cadro.domain.Section

/** The length of a section, one second at a time. */
@Composable
fun TimeStepper(id: String, section: Section) {
    val tools = LocalTools.current
    val ms = section.lengthMs
    // From 4.5 s, one step goes to 4 or 5: whole seconds are easier to reason about.
    Stepper(
        short(ms), stringResource(R.string.less_for, section.name), stringResource(R.string.more_for, section.name),
        if (ms > SECOND) ({ tools.edit(id, Edit.SetLength(section.id, (ms - 1) / SECOND * SECOND)) }) else null,
        if (ms < section.maxMs) ({ tools.edit(id, Edit.SetLength(section.id, (ms / SECOND + 1) * SECOND)) }) else null,
    )
}
