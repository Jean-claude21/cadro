package digital.kete.cadro.media

import android.content.Context
import android.graphics.SurfaceTexture
import android.os.SystemClock
import android.util.Log
import android.view.Surface
import android.view.TextureView
import androidx.annotation.OptIn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.transformer.CompositionPlayer
import androidx.media3.ui.compose.ContentFrame
import androidx.media3.ui.compose.SURFACE_TYPE_SURFACE_VIEW
import digital.kete.cadro.domain.Timeline
import kotlinx.coroutines.delay

/** Plays a whole video as it will be exported. */
@Stable
@OptIn(UnstableApi::class)
class ProjectPlayer internal constructor(private val context: Context, private val quiet: Boolean) {
    internal var player by mutableStateOf<CompositionPlayer?>(null)
    var positionMs by mutableLongStateOf(0)
        private set
    var playing by mutableStateOf(false)
        private set
    var ended by mutableStateOf(false)
        private set
    var failed by mutableStateOf(false)
        private set
    private var timeline: Timeline? = null
    private var wanted = false
    private var waitingSince = 0L
    private var wakes = 0
    private var broken = false
    private var ready = false
    private val upright = Upright()
    private val stills = Stills(12)

    /** Shows this timeline, at the same moment as before when it only changed a little. */
    fun show(timeline: Timeline, atMs: Long = positionMs) {
        if (timeline == this.timeline) return
        this.timeline = timeline
        positionMs = atMs.coerceIn(0, timeline.lengthMs)
        load()
    }

    fun play() {
        wanted = true
        if (failed) { wakes = 0; load() }
        if (ended) seek(0)
        player?.play()
    }

    fun pause() { wanted = false; player?.pause() }

    fun seek(ms: Long) {
        positionMs = ms.coerceIn(0, timeline?.lengthMs ?: 0)
        ended = false
        // Already there and loading: asking again would only load twice.
        if (player?.currentPosition != positionMs) player?.seekTo(positionMs)
    }

    internal fun open() {
        if (player != null) return
        val sound = AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build()
        player = CompositionPlayer.Builder(context).setAudioAttributes(sound, !quiet).setMediaSourceFactory(DefaultMediaSourceFactory(context, upright)).build().apply {
            if (quiet) volume = 0f
            addListener(object : Player.Listener {
                override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying }
                override fun onPlaybackStateChanged(state: Int) { if (state == Player.STATE_READY) ready = true; ended = state == Player.STATE_ENDED; if (ended) { wanted = false; positionMs = timeline?.lengthMs ?: 0 } }
                override fun onPlayerError(error: PlaybackException) { Log.e("CadroMedia", "playback failed", error); broken = true }
            })
        }
        load()
    }

    private fun load() {
        val player = player ?: return
        val timeline = timeline ?: return
        failed = false
        broken = false
        ready = false
        if (timeline.shots.isEmpty()) return player.stop()
        val size = Montage.screen(timeline.format)
        timeline.shots.zipWithNext { before, shot -> if (shot.arrives.kind.mixes) before else null }.filterNotNull().take(12).forEach { stills.ask(it, size) }
        player.setComposition(Montage(context, upright, stills).compose(timeline, size), positionMs)
        player.prepare()
        if (wanted) player.play()
    }

    /** Called many times a second while the screen lives. */
    internal fun follow() {
        val player = player ?: return
        if (player.playbackState == Player.STATE_READY) positionMs = player.currentPosition
        val now = SystemClock.elapsedRealtime()
        if (failed) return
        if (!broken && (!wanted || player.playbackState != Player.STATE_BUFFERING)) { waitingSince = 0L; if (playing) wakes = 0; return }
        if (waitingSince == 0L) waitingSince = now
        // Between two filmed clips the player can wait for ever, or lose a decoder: a new one starts from the same place.
        if (broken || now - waitingSince > (if (ready) PATIENCE else 2 * PATIENCE) * (wakes + 1)) {
            waitingSince = 0L
            if (++wakes > 4) { Log.e("CadroMedia", "playback stuck at $positionMs"); wanted = false; failed = true; return }
            Log.w("CadroMedia", "playback ${if (broken) "broke" else "waited too long"} at $positionMs, starting again from there")
            close()
            open()
        }
    }

    internal fun close() {
        player?.release()
        player = null
        playing = false
    }

    private companion object { const val PATIENCE = 2_500L }
}

/** A player that lives with the screen. [quiet] plays without sound, for speaking over the video. */
@Composable
fun rememberProjectPlayer(quiet: Boolean = false): ProjectPlayer {
    val context = LocalContext.current.applicationContext
    val player = remember { ProjectPlayer(context, quiet) }
    LifecycleStartEffect(player) { player.open(); onStopOrDispose { player.pause(); player.close() } }
    LaunchedEffect(player) { while (true) { player.follow(); delay(40) } }
    return player
}

/**
 * What the player shows, and [waiting] until its first picture is there.
 * [inPage] is for a picture among texts that scroll: the usual surface leaves a black hole around it on old phones.
 */
@OptIn(UnstableApi::class)
@Composable
fun ProjectPicture(player: ProjectPlayer, modifier: Modifier = Modifier, inPage: Boolean = false, waiting: @Composable () -> Unit = { }) {
    val shown = player.player ?: return
    if (!inPage) return ContentFrame(shown, modifier.fillMaxSize(), SURFACE_TYPE_SURFACE_VIEW, ContentScale.Fit, shutter = waiting)
    var surface by remember { mutableStateOf<Pair<Surface, Size>?>(null) }
    var drawn by remember(shown) { mutableStateOf(false) }
    val onDrawn by rememberUpdatedState { drawn = true }
    DisposableEffect(shown, surface) {
        surface?.let { (to, size) -> shown.setVideoSurface(to, size) }
        onDispose { shown.clearVideoSurface() }
    }
    Box(modifier.fillMaxSize()) {
        AndroidView({ context ->
            TextureView(context).apply {
                surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                    override fun onSurfaceTextureAvailable(texture: SurfaceTexture, width: Int, height: Int) { surface = Surface(texture) to Size(width, height) }
                    override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, width: Int, height: Int) { surface = surface?.first?.let { it to Size(width, height) } }
                    override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean { surface = null; return true }
                    override fun onSurfaceTextureUpdated(texture: SurfaceTexture) = onDrawn()
                }
            }
        }, Modifier.fillMaxSize())
        if (!drawn) waiting()
    }
}
