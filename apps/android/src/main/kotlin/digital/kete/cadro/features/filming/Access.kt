package digital.kete.cadro.features.filming

import android.Manifest
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleResumeEffect
import digital.kete.cadro.R
import digital.kete.cadro.design.Action
import digital.kete.cadro.design.Foot
import digital.kete.cadro.design.Icon
import digital.kete.cadro.design.Item
import digital.kete.cadro.design.Line
import digital.kete.cadro.design.Logo
import digital.kete.cadro.design.Look
import digital.kete.cadro.design.Message
import digital.kete.cadro.design.Quiet
import digital.kete.cadro.design.TopLine
import digital.kete.cadro.ui.LocalTools
import digital.kete.cadro.ui.Page

/** Says why, then lets Android ask. The microphone is optional: without it, one films by touch and without sound. */
@Composable
fun Access(onBack: () -> Unit, content: @Composable () -> Unit) {
    val tools = LocalTools.current
    val activity = LocalActivity.current
    var granted by rememberSaveable { mutableStateOf(tools.canFilm()) }
    var refused by rememberSaveable { mutableStateOf(false) }
    // The person may come back from Android's settings.
    LifecycleResumeEffect(Unit) { granted = tools.canFilm(); onPauseOrDispose { } }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted = tools.canFilm(); refused = !granted }
    if (granted) return content()
    Page {
        TopLine("", onBack, stringResource(R.string.back))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), Arrangement.spacedBy(14.dp, androidx.compose.ui.Alignment.CenterVertically)) {
            if (refused) {
                Message(stringResource(R.string.denied_title), stringResource(R.string.denied_text))
                Quiet(stringResource(R.string.denied_mic))
            } else {
                Logo(48.dp)
                Message(stringResource(R.string.access_title))
                Column {
                    Item(stringResource(R.string.access_camera), detail = stringResource(R.string.access_camera_text), icon = Icon.Camera)
                    Line()
                    Item(stringResource(R.string.access_mic), detail = stringResource(R.string.access_mic_text), icon = Icon.Mic)
                }
                Quiet(stringResource(R.string.access_text))
            }
        }
        Foot {
            if (refused) {
                Action(stringResource(R.string.denied_open), { activity?.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:${activity.packageName}".toUri())) }, Modifier.fillMaxWidth(), Look.PRIMARY)
                Action(stringResource(R.string.denied_back), onBack, Modifier.fillMaxWidth(), Look.GHOST)
            } else {
                Action(stringResource(R.string.access_continue), { ask.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)) }, Modifier.fillMaxWidth(), Look.PRIMARY)
                Action(stringResource(R.string.access_later), onBack, Modifier.fillMaxWidth(), Look.GHOST)
            }
        }
    }
}
