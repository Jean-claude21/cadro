package digital.kete.cadro.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import digital.kete.cadro.design.Picture
import digital.kete.cadro.design.thumbOf
import digital.kete.cadro.domain.Timeline
import digital.kete.cadro.media.ProjectPicture
import digital.kete.cadro.media.ProjectPlayer

/** The video playing; its own first picture while it loads, never a black screen. */
@Composable
fun Playing(player: ProjectPlayer, timeline: Timeline, modifier: Modifier = Modifier, inPage: Boolean = false) = ProjectPicture(player, modifier, inPage) {
    Box(Modifier.fillMaxSize().background(Color.Black), Alignment.Center) {
        timeline.shotAt(player.positionMs)?.let { Picture(thumbOf(it.take.shownFile), Modifier.aspectRatio(timeline.format.width / timeline.format.height.toFloat())) }
    }
}
