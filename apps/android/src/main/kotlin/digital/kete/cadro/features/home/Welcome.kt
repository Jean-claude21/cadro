package digital.kete.cadro.features.home

import android.content.ContentResolver
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import digital.kete.cadro.R
import digital.kete.cadro.ui.DarkScreen
import digital.kete.cadro.design.Action
import digital.kete.cadro.design.Logo
import digital.kete.cadro.design.Look
import digital.kete.cadro.design.Type
import digital.kete.cadro.media.LoopingVideo

/** The shots of the welcome film, in milliseconds, with the text each one shows. */
private val shots = listOf(2_000L to R.string.film_1, 2_000L to R.string.film_2, 2_500L to R.string.film_3, 2_500L to R.string.film_4, 3_000L to R.string.film_5)

@Composable
fun Welcome(onStart: () -> Unit, onLanguage: () -> Unit, onTerms: () -> Unit, onPrivacy: () -> Unit) = DarkScreen {
    val context = LocalContext.current
    var at by remember { mutableLongStateOf(0) }
    Box(Modifier.fillMaxSize().background(Color(0xFF0A0A0B))) {
        LoopingVideo(remember { Uri.parse("${ContentResolver.SCHEME_ANDROID_RESOURCE}://${context.packageName}/${R.raw.welcome}") }) { at = it }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color(0x9E000000), .22f to Color.Transparent, .46f to Color.Transparent, .8f to Color(0xE0000000))))
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            Row(Modifier.fillMaxWidth().padding(20.dp, 6.dp, 20.dp, 0.dp), Arrangement.spacedBy(4.dp)) {
                var from = 0L
                shots.forEach { (length, _) ->
                    val part = ((at - from) / length.toFloat()).coerceIn(0f, 1f)
                    from += length
                    Box(Modifier.weight(length.toFloat()).height(3.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = .4f))) {
                        Box(Modifier.fillMaxWidth(part).fillMaxHeight().background(Color.White))
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) {
                Logo(28.dp)
                Text(stringResource(R.string.app_name), Modifier.weight(1f), style = Type.title)
                val label = stringResource(R.string.welcome_other_language)
                Box(Modifier.size(48.dp).clickable(role = Role.Button, onClick = onLanguage).semantics { contentDescription = label }, Alignment.Center) {
                    Text(stringResource(R.string.welcome_other_code), style = Type.label)
                }
            }
            Spacer(Modifier.weight(1f))
            var from = 0L
            val text = shots.first { from += it.first; at < from || it == shots.last() }.second
            Text(
                stringResource(text), Modifier.align(Alignment.CenterHorizontally).clip(RoundedCornerShape(4.dp)).background(Color(0xE6121212)).padding(12.dp, 5.dp), style = Type.info.copy(fontWeight = Type.title.fontWeight),
            )
            Column(Modifier.padding(20.dp, 34.dp, 20.dp, 0.dp)) {
                Text(stringResource(R.string.welcome_title), Modifier.semantics { heading() }, style = Type.hero)
                Text(stringResource(R.string.welcome_text), Modifier.padding(top = 8.dp))
            }
            Column(Modifier.padding(20.dp, 16.dp, 20.dp, 4.dp)) {
                Action(stringResource(R.string.welcome_start), onStart, Modifier.fillMaxWidth(), Look.PRIMARY)
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(20.dp, Alignment.CenterHorizontally)) {
                    Link(stringResource(R.string.settings_terms), onTerms)
                    Link(stringResource(R.string.settings_privacy), onPrivacy)
                }
            }
        }
    }
}

@Composable
private fun Link(text: String, onClick: () -> Unit) = Box(Modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onClick), Alignment.Center) {
    Text(text, style = Type.small.copy(textDecoration = TextDecoration.Underline))
}
