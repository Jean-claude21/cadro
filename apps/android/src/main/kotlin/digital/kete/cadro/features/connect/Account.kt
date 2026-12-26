package digital.kete.cadro.features.connect

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import digital.kete.cadro.R
import digital.kete.cadro.design.Action
import digital.kete.cadro.design.Ask
import digital.kete.cadro.design.Foot
import digital.kete.cadro.design.Heading
import digital.kete.cadro.design.Icon
import digital.kete.cadro.design.Item
import digital.kete.cadro.design.Line
import digital.kete.cadro.design.Look
import digital.kete.cadro.design.Quiet
import digital.kete.cadro.design.TopLine
import digital.kete.cadro.design.Type
import digital.kete.cadro.ui.LocalTools
import digital.kete.cadro.ui.Page
import kotlinx.coroutines.launch

/** Everything about the account, in one place. It can always be left, and nothing here is needed to film. */
@Composable
fun AccountPage(onBack: () -> Unit) {
    val tools = LocalTools.current
    val context = LocalContext.current
    val linked by tools.link.linked.collectAsStateWithLifecycle()
    val state by tools.exchanges.state.collectAsStateWithLifecycle()
    var leaving by rememberSaveable { mutableStateOf(false) }
    Page {
        TopLine(stringResource(R.string.account), onBack, stringResource(R.string.back))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp, 8.dp, 20.dp, 24.dp)) {
            if (linked == null) {
                Text(stringResource(R.string.account_why), style = Type.title)
                Quiet(stringResource(R.string.account_optional), Modifier.padding(top = 6.dp))
            } else {
                Text(linked!!.email.ifEmpty { stringResource(R.string.account_open) }, style = Type.title)
                Quiet(stringResource(when (state) { Contact.BUSY -> R.string.account_busy; Contact.FAILED -> R.string.account_failed; Contact.DONE -> R.string.account_done; Contact.IDLE -> R.string.account_open }), Modifier.padding(top = 6.dp))
                Heading(stringResource(R.string.account_manage))
                fun web(path: String) = context.browse("${tools.link.server.trimEnd('/')}$path".toUri())
                Item(stringResource(R.string.account_assistant), detail = stringResource(R.string.account_assistant_text), onClick = { web("/account/assistant") })
                Line()
                Item(stringResource(R.string.account_links), detail = stringResource(R.string.account_links_text), onClick = { web("/account/links") })
                Line()
                Item(stringResource(R.string.account_settings), detail = stringResource(R.string.account_settings_text), onClick = { web("/account/settings") })
            }
            Heading(stringResource(R.string.account_leaves))
            Text(stringResource(R.string.account_leaves_text), style = Type.body)
            Heading(stringResource(R.string.account_stays))
            Text(stringResource(R.string.account_stays_text), style = Type.body)
        }
        Foot {
            if (linked == null) Action(stringResource(R.string.account_begin), { context.browse(tools.link.begin()) }, Modifier.fillMaxWidth(), Look.PRIMARY)
            else {
                Action(stringResource(R.string.account_now), { tools.scope.launch { tools.exchanges.exchange() } }, Modifier.fillMaxWidth(), icon = Icon.Repeat, enabled = state != Contact.BUSY)
                Action(stringResource(R.string.account_leave), { leaving = true }, Modifier.fillMaxWidth(), Look.GHOST)
            }
        }
    }
    if (leaving) Ask(stringResource(R.string.account_leave_title), stringResource(R.string.account_leave_text), { leaving = false }) {
        Action(stringResource(R.string.cancel), { leaving = false }, Modifier.fillMaxWidth())
        Action(stringResource(R.string.account_leave), { leaving = false; tools.scope.launch { tools.exchanges.leave() } }, Modifier.fillMaxWidth(), Look.BAD)
    }
}

private fun Context.browse(address: Uri) =
    try { startActivity(Intent(Intent.ACTION_VIEW, address)) } catch (_: ActivityNotFoundException) { Toast.makeText(this, R.string.account_no_browser, Toast.LENGTH_LONG).show() }
