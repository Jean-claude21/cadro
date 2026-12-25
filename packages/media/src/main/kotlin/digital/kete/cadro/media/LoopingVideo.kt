package digital.kete.cadro.media

import android.net.Uri
import androidx.annotation.OptIn
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.compose.ContentFrame
import androidx.media3.ui.compose.SURFACE_TYPE_TEXTURE_VIEW
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay

/** Plays a video in a loop, without sound, filling its place. It releases its player whenever it is not visible. */
@OptIn(UnstableApi::class)
@Composable
fun LoopingVideo(uri: Uri, modifier: Modifier = Modifier, onPosition: ((Long) -> Unit)? = null) {
    val context = LocalContext.current
    var player by remember { mutableStateOf<ExoPlayer?>(null) }
    LifecycleStartEffect(uri) {
        val own = ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(uri))
            volume = 0f
            repeatMode = Player.REPEAT_MODE_ONE
            playWhenReady = true
            prepare()
        }
        player = own
        onStopOrDispose { player = null; own.release() }
    }
    player?.let { current ->
        ContentFrame(current, modifier.fillMaxSize(), SURFACE_TYPE_TEXTURE_VIEW, ContentScale.Crop)
        if (onPosition != null) LaunchedEffect(current) { while (true) { onPosition(current.currentPosition); delay(50) } }
    }
}
