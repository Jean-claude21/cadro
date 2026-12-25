package digital.kete.cadro.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import digital.kete.cadro.Tools
import digital.kete.cadro.design.palette
import digital.kete.cadro.domain.Edit
import digital.kete.cadro.domain.Project
import kotlinx.coroutines.launch

val LocalTools = staticCompositionLocalOf<Tools> { error("tools are provided by the activity") }

/** A project as it changes. Null while it loads, and once it is deleted. */
@Composable
fun project(id: String): State<Project?> {
    val tools = LocalTools.current
    return remember(id) { tools.store.project(id) }.collectAsStateWithLifecycle(null)
}

/** Edits finish even when the screen is left. */
fun Tools.edit(id: String, vararg edits: Edit) { scope.launch { store.edit(id, *edits) } }

/** The surface of a screen, inside the system bars. */
@Composable
fun Page(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.fillMaxSize().background(palette.panel).safeDrawingPadding(), content = content)
