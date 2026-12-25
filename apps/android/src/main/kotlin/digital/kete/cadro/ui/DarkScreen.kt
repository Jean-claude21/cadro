package digital.kete.cadro.ui

import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.LocalActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import digital.kete.cadro.design.CadroTheme

private var open = 0

/** A screen over a picture: always dark, the phone's own bars included. */
@Composable
fun DarkScreen(content: @Composable () -> Unit) {
    val activity = LocalActivity.current as? ComponentActivity
    DisposableEffect(activity) {
        open++
        activity?.enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        // While one screen replaces another, both exist: the bars change back with the last one.
        onDispose { if (--open == 0) activity?.enableEdgeToEdge() }
    }
    CadroTheme(camera = true, content = content)
}
