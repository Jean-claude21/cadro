package digital.kete.cadro.media

import android.content.Context
import android.media.MediaCodecList
import android.media.MediaFormat
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.Clock
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSourceBitmapLoader
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultAssetLoaderFactory
import androidx.media3.transformer.DefaultDecoderFactory
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import digital.kete.cadro.domain.Timeline
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.io.File

/** Writes a timeline to one vertical video file. */
@OptIn(UnstableApi::class)
class Exporter(private val context: Context) {
    /** Room needed for this video: what the encoder may write, twice, because it is copied to the gallery. */
    fun bytesFor(timeline: Timeline): Long = timeline.lengthMs / 1_000 * BITS / 8 * 2 + 50L * 1024 * 1024

    /** Cancelling the coroutine stops the export. Throws when the video cannot be made. */
    suspend fun export(timeline: Timeline, to: File, onProgress: (Int) -> Unit) = withContext(Dispatchers.Main) {
        val done = CompletableDeferred<Unit>()
        val encoders = DefaultEncoderFactory.Builder(context).setEnableFallback(true).setRequestedVideoEncoderSettings(VideoEncoderSettings.Builder().setBitrate(BITS).build()).build()
        val upright = Upright()
        val files = DefaultAssetLoaderFactory(context, DefaultDecoderFactory.Builder(context).build(), Clock.DEFAULT, DefaultMediaSourceFactory(context, upright), DataSourceBitmapLoader.Builder(context).build())
        val transformer = Transformer.Builder(context).setAssetLoaderFactory(files).setVideoMimeType(MimeTypes.VIDEO_H264).setAudioMimeType(MimeTypes.AUDIO_AAC).setEncoderFactory(encoders)
            // Written standing when the phone can; otherwise lying down with a note to turn it, never smaller.
            .setPortraitEncodingEnabled(writesStanding())
            .addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, result: ExportResult) { done.complete(Unit) }
                override fun onError(composition: Composition, result: ExportResult, error: ExportException) { Log.e("CadroMedia", "export failed: ${error.errorCodeName}", error); done.completeExceptionally(error) }
            }).build()
        transformer.start(Montage(context, upright).compose(timeline, Montage.FULL), to.path)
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

    private fun writesStanding() = MediaCodecList(MediaCodecList.REGULAR_CODECS).findEncoderForFormat(MediaFormat.createVideoFormat(MimeTypes.VIDEO_H264, Montage.FULL.width, Montage.FULL.height)) != null

    private companion object { const val BITS = 10_000_000 }
}
