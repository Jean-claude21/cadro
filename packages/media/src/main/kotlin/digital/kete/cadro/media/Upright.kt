package digital.kete.cadro.media

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.DataReader
import androidx.media3.common.Format
import androidx.media3.common.util.ParsableByteArray
import androidx.media3.common.util.UnstableApi
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorInput
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.PositionHolder
import androidx.media3.extractor.SeekMap
import androidx.media3.extractor.TrackOutput
import java.util.concurrent.ConcurrentHashMap

/**
 * Phones film lying down and write "turn me" in the file. Some decoders forget to turn the picture while playing,
 * so none is asked to: the turn is taken out of what they read, kept here, and done by [Framed].
 */
@OptIn(UnstableApi::class)
internal class Upright : ExtractorsFactory {
    private val turns = ConcurrentHashMap<Uri, Int>()

    /** Degrees to the right, known once the file starts being read. */
    fun turn(uri: Uri): Int = turns[uri] ?: 0

    override fun createExtractors(): Array<Extractor> = DefaultExtractorsFactory().createExtractors()

    override fun createExtractors(uri: Uri, responseHeaders: Map<String, List<String>>): Array<Extractor> =
        DefaultExtractorsFactory().createExtractors(uri, responseHeaders).map { Reader(it, uri) }.toTypedArray()

    private inner class Reader(private val given: Extractor, private val uri: Uri) : Extractor {
        override fun sniff(input: ExtractorInput) = given.sniff(input)
        override fun getSniffFailureDetails() = given.sniffFailureDetails
        override fun init(output: ExtractorOutput) = given.init(Tracks(output, uri))
        override fun read(input: ExtractorInput, seekPosition: PositionHolder) = given.read(input, seekPosition)
        override fun seek(position: Long, timeUs: Long) = given.seek(position, timeUs)
        override fun release() = given.release()
        override fun getUnderlyingImplementation(): Extractor = given.underlyingImplementation
    }

    private inner class Tracks(private val to: ExtractorOutput, private val uri: Uri) : ExtractorOutput {
        private val known = HashMap<Int, TrackOutput>()
        override fun track(id: Int, type: Int): TrackOutput = known.getOrPut(id) { Track(to.track(id, type), uri) }
        override fun endTracks() = to.endTracks()
        override fun seekMap(seekMap: SeekMap) = to.seekMap(seekMap)
    }

    private inner class Track(private val to: TrackOutput, private val uri: Uri) : TrackOutput {
        override fun durationUs(durationUs: Long) = to.durationUs(durationUs)
        override fun format(format: Format) {
            if (format.rotationDegrees == 0) return to.format(format)
            turns[uri] = format.rotationDegrees
            to.format(format.buildUpon().setRotationDegrees(0).build())
        }
        override fun sampleData(input: DataReader, length: Int, allowEndOfInput: Boolean, part: Int) = to.sampleData(input, length, allowEndOfInput, part)
        override fun sampleData(data: ParsableByteArray, length: Int, part: Int) = to.sampleData(data, length, part)
        override fun sampleMetadata(timeUs: Long, flags: Int, size: Int, offset: Int, cryptoData: TrackOutput.CryptoData?) = to.sampleMetadata(timeUs, flags, size, offset, cryptoData)
    }
}
