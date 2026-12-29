package digital.kete.cadro.media

import android.content.Context
import android.media.MediaCodecList
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.Clock
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSourceBitmapLoader
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultAssetLoaderFactory
import androidx.media3.transformer.DefaultDecoderFactory
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import digital.kete.cadro.domain.Backdrop
import digital.kete.cadro.domain.Framing
import digital.kete.cadro.domain.Take
import digital.kete.cadro.domain.Timeline
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Writes a timeline to one video file. */
@OptIn(UnstableApi::class)
class Exporter(private val context: Context) {
    /** Room needed for this video: what the encoder may write, twice, because it is copied to the gallery. */
    fun bytesFor(timeline: Timeline): Long = timeline.lengthMs / 1_000 * BITS / 8 * 2 + 50L * 1024 * 1024

    /** Cancelling the coroutine stops the export. Throws when the video cannot be made. */
    suspend fun export(timeline: Timeline, to: File, onProgress: (Int) -> Unit) = withContext(Dispatchers.Main) {
        val upright = Upright()
        run(Montage(context, upright).compose(timeline, Montage.full(timeline.format)), upright, Montage.full(timeline.format), to, onProgress)
    }

    /**
     * Makes a new file of a take where only the place behind the person changes. The take is left alone, and the new
     * file has the same length: what was cut, heard and framed stays right.
     */
    suspend fun behind(take: Take, backdrop: Backdrop, tint: Int?, picture: File?, person: PersonFinder, to: File, onProgress: (Int) -> Unit) = withContext(Dispatchers.Main) {
        val upright = Upright()
        val size = withContext(Dispatchers.IO) { shapeOf(take.file) }
        val uri = Uri.fromFile(File(take.file))
        val whole = EditedMediaItem.Builder(MediaItem.fromUri(uri)).setEffects(Effects(emptyList(), listOf(Framed(size, Framing(), 0) { upright.turn(uri) }, Behind(person, backdrop, tint, picture)))).build()
        val composition = Composition.Builder(listOf(EditedMediaItemSequence.Builder(whole).build())).setHdrMode(Composition.HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_OPEN_GL).build()
        run(composition, upright, size, to, onProgress)
    }

    /** The size of a video once it stands, never larger than what is delivered. */
    private fun shapeOf(file: String): Size = MediaMetadataRetriever().run {
        try {
            setDataSource(file)
            fun read(key: Int) = extractMetadata(key)?.toIntOrNull() ?: 0
            val turned = read(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION) % 180 != 0
            val w = read(if (turned) MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT else MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
            val h = read(if (turned) MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH else MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
            require(w > 0 && h > 0) { "no picture in $file" }
            val scale = minOf(1f, 1080f / minOf(w, h), 1920f / maxOf(w, h))
            Size((w * scale / 2).toInt() * 2, (h * scale / 2).toInt() * 2)
        } finally { release() }
    }

    private suspend fun run(composition: Composition, upright: Upright, size: Size, to: File, onProgress: (Int) -> Unit) {
        val done = CompletableDeferred<Unit>()
        val encoders = DefaultEncoderFactory.Builder(context).setEnableFallback(true).setRequestedVideoEncoderSettings(VideoEncoderSettings.Builder().setBitrate(BITS).build()).build()
        val files = DefaultAssetLoaderFactory(context, DefaultDecoderFactory.Builder(context).build(), Clock.DEFAULT, DefaultMediaSourceFactory(context, upright), DataSourceBitmapLoader.Builder(context).build())
        val transformer = Transformer.Builder(context).setAssetLoaderFactory(files).setVideoMimeType(MimeTypes.VIDEO_H264).setAudioMimeType(MimeTypes.AUDIO_AAC).setEncoderFactory(encoders)
            // Written standing when the phone can; otherwise lying down with a note to turn it, never smaller.
            .setPortraitEncodingEnabled(writesStanding(size))
            .addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, result: ExportResult) { done.complete(Unit) }
                override fun onError(composition: Composition, result: ExportResult, error: ExportException) { Log.e("CadroMedia", "export failed: ${error.errorCodeName}", error); done.completeExceptionally(error) }
            }).build()
        transformer.start(composition, to.path)
        try {
            coroutineScope {
                val watch = launch {
                    val holder = ProgressHolder()
                    while (true) { if (transformer.getProgress(holder) == Transformer.PROGRESS_STATE_AVAILABLE) onProgress(holder.progress); delay(250) }
                }
                done.await()
                watch.cancel()
            }
        } finally { if (!done.isCompleted) transformer.cancel() }
    }

    private fun writesStanding(size: Size) = MediaCodecList(MediaCodecList.REGULAR_CODECS).findEncoderForFormat(MediaFormat.createVideoFormat(MimeTypes.VIDEO_H264, size.width, size.height)) != null

    private companion object { const val BITS = 10_000_000 }
}
