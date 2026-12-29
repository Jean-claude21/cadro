package digital.kete.cadro.media

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.test.platform.app.InstrumentationRegistry
import digital.kete.cadro.domain.Backdrop
import digital.kete.cadro.domain.Caption
import digital.kete.cadro.domain.CaptionMotion
import digital.kete.cadro.domain.Corner
import digital.kete.cadro.domain.Cover
import digital.kete.cadro.domain.Dress
import digital.kete.cadro.domain.Format
import digital.kete.cadro.domain.Framing
import digital.kete.cadro.domain.Hold
import digital.kete.cadro.domain.Pace
import digital.kete.cadro.domain.Passage
import digital.kete.cadro.domain.Project
import digital.kete.cadro.domain.Scene
import digital.kete.cadro.domain.Section
import digital.kete.cadro.domain.Sound
import digital.kete.cadro.domain.SoundRole
import digital.kete.cadro.domain.Span
import digital.kete.cadro.domain.Take
import digital.kete.cadro.domain.TakeKind
import digital.kete.cadro.domain.TextPosition
import digital.kete.cadro.domain.TextStyle
import digital.kete.cadro.domain.Timeline
import digital.kete.cadro.domain.Transition
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Exports for real, then looks at and listens to the file that comes out. */
class MontageTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val folder = File(context.cacheDir, "montage").apply { deleteRecursively(); mkdirs() }
    private var number = 0
    private fun file(extension: String) = File(folder, "${number++}.$extension")

    @After fun clean() { folder.deleteRecursively() }

    /** Red on the left, blue on the right; a green band on top. */
    private fun picture(w: Int, h: Int, extension: String = "jpg"): File = file(extension).also { file ->
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val paint = Paint()
        Canvas(bitmap).apply {
            drawColor(Color.BLUE)
            drawRect(0f, 0f, w / 2f, h.toFloat(), paint.apply { color = Color.RED })
            drawRect(0f, 0f, w.toFloat(), h / 8f, paint.apply { color = Color.GREEN })
        }
        file.outputStream().use { bitmap.compress(if (extension == "png") Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, 95, it) }
    }

    private fun tone(seconds: Int, loud: Float = .5f, rate: Int = 44_100): File = file("wav").also { file ->
        val samples = seconds * rate
        val data = ByteBuffer.allocate(44 + samples * 2).order(ByteOrder.LITTLE_ENDIAN)
        data.put("RIFF".toByteArray()).putInt(36 + samples * 2).put("WAVEfmt ".toByteArray()).putInt(16).putShort(1).putShort(1).putInt(rate).putInt(rate * 2).putShort(2).putShort(16).put("data".toByteArray()).putInt(samples * 2)
        repeat(samples) { data.putShort((sin(2 * PI * 440 * it / rate) * loud * 32767).toInt().toShort()) }
        file.writeBytes(data.array())
    }

    private fun shown(file: File, ms: Long, framing: Framing = Framing(), text: String = "", drift: Boolean = false) = Take(kind = TakeKind.PICTURE, file = file.path, lengthMs = 0, keptMs = ms, framing = framing, drift = drift).let {
        Section(name = "a", plannedMs = ms, takes = listOf(it), takeId = it.id, text = text)
    }

    private fun filmed(file: File, length: Long, start: Long, kept: Long, silences: List<Span> = emptyList(), muted: Boolean = false) =
        Take(kind = TakeKind.FILMED, file = file.path, lengthMs = length, startMs = start, keptMs = kept, silences = silences).let { Section(name = "v", plannedMs = kept, takes = listOf(it), takeId = it.id, muted = muted) }

    private fun project(vararg sections: Section, sounds: List<Sound> = emptyList(), style: TextStyle = TextStyle.LABEL) = Project(title = "t", createdAt = 0, sections = sections.toList(), sounds = sounds, textStyle = style)

    private fun export(project: Project, withTexts: Boolean = true): File = file("mp4").also { runBlocking { Exporter(context).export(Timeline.of(project, withTexts), it) { } } }

    private fun info(file: File, key: Int) = MediaMetadataRetriever().run { try { setDataSource(file.path); extractMetadata(key) } finally { release() } }
    private fun length(file: File) = info(file, MediaMetadataRetriever.METADATA_KEY_DURATION)!!.toLong()
    private fun frame(file: File, ms: Long): Bitmap = MediaMetadataRetriever().run { try { setDataSource(file.path); getFrameAtTime(ms * 1_000, MediaMetadataRetriever.OPTION_CLOSEST)!! } finally { release() } }
    private fun Bitmap.at(x: Float, y: Float) = getPixel((x * (width - 1)).toInt(), (y * (height - 1)).toInt())
    private fun like(expected: Int, found: Int) = assertTrue("wanted ${Integer.toHexString(expected)}, found ${Integer.toHexString(found)}", abs(Color.red(expected) - Color.red(found)) < 70 && abs(Color.green(expected) - Color.green(found)) < 70 && abs(Color.blue(expected) - Color.blue(found)) < 70)
    private fun loudness(file: File, from: Long, to: Long): Float = runBlocking { Levels.of(file.path) }.let { all -> all.subList((from / Levels.STEP_MS).toInt(), (to / Levels.STEP_MS).toInt().coerceAtMost(all.size)) }.average().toFloat()

    /** Two clips cut from longer files, then a picture: the player must reach the end by itself. */
    @Test fun playingGoesFromOneClipToTheNext() {
        val clip = export(project(shown(picture(1080, 1920), 6_000, drift = true)))
        frame(export(project(filmed(clip, 6_000, 1_000, 2_000))), 500).let { like(Color.RED, it.at(.1f, .6f)); like(Color.BLUE, it.at(.85f, .6f)); like(Color.GREEN, it.at(.2f, .03f)) }
        val video = project(filmed(clip, 6_000, 1_800, 3_000), filmed(clip, 6_000, 1_500, 3_000), shown(picture(1080, 1920), 1_000))
        val reader = android.media.ImageReader.newInstance(720, 1280, android.graphics.PixelFormat.RGBA_8888, 3)
        var seen: Bitmap? = null
        val screen = reader.surface
        val main = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
        val player = ProjectPlayer(context, true)
        main.runOnMainSync { player.open(); player.player!!.setVideoSurface(screen, androidx.media3.common.util.Size(720, 1280)); player.show(Timeline.of(video), 0); player.play() }
        val limit = System.currentTimeMillis() + 40_000
        var ended = false
        while (!ended && System.currentTimeMillis() < limit) { Thread.sleep(60)
            reader.acquireLatestImage()?.use { image ->
                val plane = image.planes[0]
                if (seen == null) seen = Bitmap.createBitmap(plane.rowStride / plane.pixelStride, image.height, Bitmap.Config.ARGB_8888).apply { copyPixelsFromBuffer(plane.buffer) }
            }
            main.runOnMainSync { player.follow(); ended = player.ended } }
        val at = player.positionMs
        main.runOnMainSync { player.close() }
        assertTrue("stopped at $at ms, failed: ${player.failed}", ended)
        seen!!.let {
            it.compress(Bitmap.CompressFormat.PNG, 90, File(androidx.test.platform.app.InstrumentationRegistry.getArguments().getString("additionalTestOutputDir") ?: folder.path, "playing.png").apply { parentFile!!.mkdirs() }.outputStream())
            like(Color.RED, it.at(.1f, .6f)); like(Color.BLUE, it.at(.85f, .6f)); like(Color.GREEN, it.at(.2f, .03f))
        }
    }

    @Test fun theShapeOfASoundIsRead() {
        val all = runBlocking { Levels.of(tone(2).path) }
        assertTrue("$all", all.size in 38..41 && all.drop(2).dropLast(2).all { it > .1f })
    }

    @Test fun picturesFillTheVerticalFrameAsTheyWereCropped() {
        val wide = picture(1600, 900)
        val tall = picture(400, 1600)
        val out = export(project(shown(wide, 1_000, Framing(1f, -1f, 0f)), shown(wide, 1_000, Framing(1f, 1f, 0f)), shown(wide, 1_000), shown(tall, 1_000, Framing(1f, 0f, -1f)), shown(tall, 1_000, Framing(1f, 0f, 1f)), shown(tall, 1_000, Framing(2f, 0f, -1f))))
        assertEquals("1080x1920", frame(out, 100).run { "${width}x$height" })
        assertTrue("length ${length(out)}", abs(length(out) - 6_000) < 200)
        frame(out, 500).let { like(Color.RED, it.at(.1f, .6f)); like(Color.RED, it.at(.9f, .6f)) }
        frame(out, 1_500).let { like(Color.BLUE, it.at(.1f, .6f)); like(Color.BLUE, it.at(.9f, .6f)) }
        frame(out, 2_500).let { like(Color.RED, it.at(.1f, .6f)); like(Color.BLUE, it.at(.9f, .6f)); like(Color.GREEN, it.at(.5f, .03f)) }
        // Moved up: the top of the picture shows. Moved down: it does not.
        frame(out, 3_500).let { like(Color.GREEN, it.at(.5f, .1f)); like(Color.RED, it.at(.1f, .5f)) }
        frame(out, 4_500).let { like(Color.RED, it.at(.1f, .05f)); like(Color.BLUE, it.at(.9f, .05f)) }
        frame(out, 5_500).let { like(Color.GREEN, it.at(.5f, .5f)); like(Color.RED, it.at(.1f, .95f)) }
    }

    @Test fun aPictureMovesGentlyOnlyWhenAsked() {
        val picture = picture(1080, 1920)
        // The green band ends at 12.5 % of the height, and at 9.9 % once the picture has come closer.
        val moving = export(project(shown(picture, 3_000, drift = true)))
        like(Color.GREEN, frame(moving, 100).at(.2f, .112f)); like(Color.RED, frame(moving, 2_900).at(.2f, .112f))
        val still = export(project(shown(picture, 3_000)))
        like(Color.GREEN, frame(still, 100).at(.2f, .112f)); like(Color.GREEN, frame(still, 2_900).at(.2f, .112f))
    }

    @Test fun textsAreBurnedOnlyWhenAsked() {
        val project = project(shown(picture(1080, 1920), 1_000, text = "Hello there"), shown(picture(1080, 1920), 1_000))
        val with = export(project)
        fun white(bitmap: Bitmap, from: Float, to: Float) = (0..60).sumOf { y -> (0..60).count { x -> bitmap.at(x / 60f, from + (to - from) * y / 60f).let { Color.red(it) > 200 && Color.green(it) > 200 && Color.blue(it) > 200 } } }
        assertTrue(white(frame(with, 500), .7f, .85f) > 100)
        assertEquals(0, white(frame(with, 1_500), .7f, .85f))
        assertEquals(0, white(frame(export(project, false), 500), .7f, .85f))
        val top = project.copy(sections = project.sections.map { it.copy(textPosition = TextPosition.TOP) })
        frame(export(top), 500).let { assertTrue(white(it, .08f, .2f) > 100); assertEquals(0, white(it, .7f, .85f)) }
    }

    private fun white(bitmap: Bitmap, from: Float, to: Float) = (0..60).sumOf { y -> (0..60).count { x -> bitmap.at(x / 60f, from + (to - from) * y / 60f).let { Color.red(it) > 200 && Color.green(it) > 200 && Color.blue(it) > 200 } } }

    /** What the player draws once it stands at [ms]. */
    private fun still(project: Project, ms: Long): Bitmap {
        val reader = android.media.ImageReader.newInstance(720, 1280, android.graphics.PixelFormat.RGBA_8888, 3)
        val main = InstrumentationRegistry.getInstrumentation()
        val player = ProjectPlayer(context, true)
        main.runOnMainSync { player.open(); player.player!!.setVideoSurface(reader.surface, androidx.media3.common.util.Size(720, 1280)); player.show(Timeline.of(project), 0); player.seek(ms) }
        var seen: Bitmap? = null
        val limit = System.currentTimeMillis() + 6_000
        while (System.currentTimeMillis() < limit) { Thread.sleep(60); reader.acquireLatestImage()?.use { image ->
            val plane = image.planes[0]
            seen = Bitmap.createBitmap(plane.rowStride / plane.pixelStride, image.height, Bitmap.Config.ARGB_8888).apply { copyPixelsFromBuffer(plane.buffer) }
        } }
        main.runOnMainSync { player.close() }
        return seen!!
    }

    @Test fun captionsComeAtTheirMomentInTheFileAndInThePlayer() {
        val clip = export(project(shown(picture(1080, 1920), 5_000)))
        val said = filmed(clip, 5_000, 1_000, 3_000).let { s -> s.copy(takes = s.takes.map { it.copy(captions = listOf(Caption(2_000, 2_800, "Hello there"))) }) }
        // The second time, half a second is skipped before the line.
        val cut = said.copy(id = "cut", takes = said.takes.map { it.copy(cuts = listOf(Span(1_200, 1_700)), cut = true) })
        val project = project(said, cut)
        val out = export(project)
        assertTrue("length ${length(out)}", abs(length(out) - 5_500) < 200)
        listOf(500L to false, 1_400L to true, 2_400L to false, 3_200L to false, 3_900L to true, 5_000L to false).forEach { (ms, there) ->
            val count = white(frame(out, ms), .72f, .83f)
            assertEquals("file at $ms: $count", there, count > 60)
        }
        listOf(1_400L to true, 2_400L to false, 3_900L to true).forEach { (ms, there) -> val count = white(still(project, ms), .72f, .83f); assertEquals("player at $ms: $count", there, count > 60) }
    }

    @Test fun soundsAreHeardWhereTheyShouldBe() {
        // A video with a steady tone, as if it had been filmed.
        val source = export(project(shown(picture(1080, 1920), 6_000), sounds = listOf(Sound(role = SoundRole.MUSIC, file = tone(6).path, lengthMs = 6_000))))
        assertTrue("source is silent", loudness(source, 500, 5_500) > .2f)
        val quiet = file("wav").also { q -> tone(6, .0001f).copyTo(q) }
        val project = project(
            filmed(source, 6_000, 1_000, 3_000, listOf(Span(2_000, 3_000))), filmed(source, 6_000, 0, 1_000, muted = true), shown(picture(500, 500), 1_000), filmed(source, 6_000, 0, 3_000),
            // Speaks (silently here) from 6 to 7 s.
            sounds = listOf(Sound(role = SoundRole.VOICE, file = quiet.path, lengthMs = 6_000, atMs = 5_000, speech = listOf(Span(1_000, 2_000)))),
        )
        val out = export(project)
        assertTrue("length ${length(out)}", abs(length(out) - 8_000) < 200)
        val full = loudness(out, 200, 800)
        assertTrue("start $full", full > .2f)
        assertTrue("the silenced word", loudness(out, 1_150, 1_850) < .02f)
        assertTrue("sound is back", loudness(out, 2_150, 2_850) > .2f)
        assertTrue("muted section", loudness(out, 3_150, 3_850) < .02f)
        assertTrue("picture", loudness(out, 4_150, 4_850) < .02f)
        assertEquals("under the voice", full * Timeline.LOW, loudness(out, 6_150, 6_850), full * .1f)
        assertTrue("after the voice", loudness(out, 7_350, 7_850) > full * .8f)
    }

    @Test fun musicTakesTheChosenPartAndFadesOut() {
        val out = export(project(shown(picture(300, 900), 5_000), sounds = listOf(Sound(role = SoundRole.MUSIC, file = tone(12, rate = 48_000).path, lengthMs = 12_000, fromMs = 3_000, volume = 50, fadeOut = true))))
        assertTrue("length ${length(out)}", abs(length(out) - 5_000) < 200)
        val full = loudness(out, 500, 3_000)
        assertEquals(.5f * .5f / 1.414f, full, .04f)
        assertTrue(loudness(out, 4_600, 4_900) < full * .35f)
    }

    @Test fun whatIsImportedIsCopiedAndReadable() = runBlocking {
        val importer = Importer(context) { file(it) }
        val png = picture(3_000, 2_000, "png")
        val picture = importer.take(Uri.fromFile(png), 2_000)!!
        assertTrue(png.delete() && File(picture.file).exists() && File("${picture.file}.thumb.jpg").exists())
        assertEquals(2_000L, picture.keptMs)
        val broken = file("jpg").apply { writeText("not a picture") }
        assertNull(importer.take(Uri.fromFile(broken), 2_000))
        val music = importer.music(Uri.fromFile(tone(3)))
        assertNotNull(music)
        assertEquals(3_000.0, music!!.lengthMs.toDouble(), 100.0)
        assertNull(importer.music(Uri.fromFile(broken)))
        assertNull(importer.music(Uri.fromFile(File(picture.file))))
    }

    @Test fun usualMusicFilesAreHeard() = runBlocking {
        val importer = Importer(context) { file(it) }
        val given = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().context.assets
        listOf("mp3", "m4a", "ogg").forEach { kind ->
            val copy = file(kind).also { to -> given.open("tone.$kind").use { from -> to.outputStream().use(from::copyTo) } }
            val music = importer.music(Uri.fromFile(copy))
            assertNotNull(kind, music)
            assertEquals(kind, 3_000.0, music!!.lengthMs.toDouble(), 150.0)
            val out = export(project(shown(picture(300, 900), 2_000), sounds = listOf(music.copy(volume = 100, fadeOut = false))))
            assertTrue("$kind is silent", loudness(out, 300, 1_700) > .03f)
        }
    }

    @Test fun aPictureTakenSidewaysStandsUp() = runBlocking {
        val sideways = picture(1_600, 900).also { file -> android.media.ExifInterface(file.path).apply { setAttribute(android.media.ExifInterface.TAG_ORIENTATION, "6"); saveAttributes() } }
        val take = Importer(context) { file(it) }.take(Uri.fromFile(sideways), 1_000)!!
        // Turned a quarter to the right: what was on the left is now on top, what was on top is now on the right.
        val out = export(project(Section(name = "a", plannedMs = 1_000, takes = listOf(take.copy(drift = false)), takeId = take.id)))
        frame(out, 500).let { like(Color.RED, it.at(.3f, .2f)); like(Color.BLUE, it.at(.3f, .8f)); like(Color.GREEN, it.at(.96f, .5f)) }
    }

    @Test fun aVideoThatCannotBeReadFailsClearly() {
        val broken = file("mp4").apply { writeText("not a video") }
        assertTrue(runCatching { export(project(filmed(broken, 3_000, 0, 2_000))) }.isFailure)
    }

    @Test fun transitionsLeaveTheLengthAndShowOnlyAtTheEdges() {
        val picture = picture(1080, 1920)
        val project = project(shown(picture, 2_000, text = "Hello there"), shown(picture, 2_000))
        val black = export(project.copy(transition = Transition.FADE))
        assertTrue("length ${length(black)}", abs(length(black) - 4_000) < 200)
        frame(black, 1_000).let { like(Color.RED, it.at(.1f, .6f)); like(Color.BLUE, it.at(.9f, .6f)) }
        frame(black, 1_970).let { like(Color.BLACK, it.at(.1f, .6f)); assertTrue("the text stays readable", white(it, .7f, .83f) > 100) }
        like(Color.RED, frame(black, 30).at(.1f, .6f)); like(Color.RED, frame(black, 3_900).at(.1f, .6f))
        like(Color.WHITE, frame(export(project.copy(transition = Transition.FLASH)), 1_970).at(.1f, .4f))
        // Closer: the green band is pushed out.
        val zoom = export(project.copy(transition = Transition.ZOOM))
        like(Color.GREEN, frame(zoom, 1_000).at(.2f, .1f)); like(Color.RED, frame(zoom, 1_970).at(.2f, .1f))
        like(Color.BLACK, still(project.copy(transition = Transition.FADE), 1_990).at(.1f, .6f))
    }

    /** One film with every transition that mixes two pictures, and what each of them looks like halfway. */
    @Test fun twoPicturesAreReallySeenTogether() {
        val plain = file("png").also { file -> val b = Bitmap.createBitmap(1080, 1920, Bitmap.Config.ARGB_8888); b.eraseColor(Color.YELLOW); file.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        val kinds = Transition.entries.filter { it.mixes }
        val first = picture(1080, 1920)
        val sections = List(kinds.size + 1) { i -> shown(if (i % 2 == 0) first else plain, 1_000).let { if (i == 0) it else it.copy(id = "s$i", arrival = Passage(kinds[i - 1], Pace(500))) } }
        val film = export(project(*sections.toTypedArray()))
        assertTrue("length ${length(film)}", abs(length(film) - sections.size * 1_000L) < 200)
        val folder = InstrumentationRegistry.getArguments().getString("additionalTestOutputDir")?.let(::File)
        fun near(wanted: Int, found: Int, most: Int = 80) = listOf(Color.red(wanted) - Color.red(found), Color.green(wanted) - Color.green(found), Color.blue(wanted) - Color.blue(found)).all { abs(it) < most }
        // The picture with three colours, as it is when nothing happens to it.
        fun alone(x: Int, y: Int) = if (y == 1) Color.GREEN else if (x < 5) Color.RED else Color.BLUE
        val wrong = mutableListOf<String>()
        kinds.forEachIndexed { i, kind ->
            val at = (i + 1) * 1_000L
            val half = frame(film, at + 250)
            folder?.let { half.compress(Bitmap.CompressFormat.JPEG, 80, File(it.apply { mkdirs() }, "transition.${i + 1}.${kind.name}.jpg").outputStream()) }
            // Halfway is neither of the two pictures alone. The middle column is left out: it is an edge.
            val points = (1..9).filter { it != 5 }.flatMap { x -> (1..9).map { y -> Triple(x, y, half.at(x / 10f, y / 10f)) } }
            if (points.all { near(Color.YELLOW, it.third, 30) }) wrong += "$kind halfway is one picture alone"
            if (points.all { near(alone(it.first, it.second), it.third, 30) }) wrong += "$kind halfway is the other picture alone"
            // Once over, the picture is alone and untouched.
            frame(film, at + 700).let { after -> if (i % 2 == 0) { if (!near(Color.YELLOW, after.at(.3f, .6f))) wrong += "$kind after" } else if (!near(Color.RED, after.at(.1f, .6f)) || !near(Color.BLUE, after.at(.9f, .6f)) || !near(Color.GREEN, after.at(.5f, .05f))) wrong += "$kind after" }
        }
        assertTrue(wrong.toString(), wrong.isEmpty())
        // At its very start a wipe still shows the picture before, standing as it was.
        val wipe = kinds.indexOf(Transition.WIPE)
        frame(film, (wipe + 1) * 1_000L + 60).let { if (wipe % 2 == 0) { like(Color.GREEN, it.at(.2f, .05f)); like(Color.RED, it.at(.1f, .6f)) } else like(Color.YELLOW, it.at(.1f, .6f)) }
    }

    @Test fun speedStillPictureAndSoundAround() {
        // A clip that goes from quiet to loud halfway, so that the sound says where it is read.
        val clip = export(project(shown(picture(1080, 1920), 4_000), sounds = listOf(Sound(role = SoundRole.MUSIC, file = tone(4).path, lengthMs = 4_000, atMs = 2_000))))
        val section = filmed(clip, 4_000, 0, 4_000)
        val slow = section.copy(takes = section.takes.map { it.copy(speed = 50) })
        export(project(slow)).let { file ->
            assertTrue("slow ${length(file)}", abs(length(file) - 8_000) < 300)
            assertTrue("quiet first", loudness(file, 1_000, 3_300) < .05f); assertTrue("loud then", loudness(file, 4_800, 7_500) > .1f)
        }
        val fast = section.copy(takes = section.takes.map { it.copy(speed = 200) })
        export(project(fast)).let { file -> assertTrue("fast ${length(file)}", abs(length(file) - 2_000) < 300); like(Color.RED, frame(file, 1_500).at(.1f, .6f)) }
        // The clip, a yellow still picture in its middle, then the rest.
        val still = file("jpg").also { file -> val b = Bitmap.createBitmap(1080, 1920, Bitmap.Config.ARGB_8888); b.eraseColor(Color.YELLOW); file.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 95, it) } }
        export(project(section.copy(takes = section.takes.map { it.copy(hold = Hold(still.path, 2_000, 1_000)) }))).let { file ->
            assertTrue("held ${length(file)}", abs(length(file) - 5_000) < 300)
            like(Color.RED, frame(file, 1_500).at(.1f, .6f)); like(Color.YELLOW, frame(file, 2_500).at(.1f, .6f)); like(Color.RED, frame(file, 3_500).at(.1f, .6f))
        }
        // The loud half is not shown, but heard under the picture that follows.
        val quiet = filmed(clip, 4_000, 0, 2_000)
        val after = shown(picture(1080, 1920), 2_000)
        assertTrue(loudness(export(project(quiet, after)), 2_300, 3_700) < .05f)
        export(project(quiet.copy(soundAfterMs = 1_000), after)).let { file ->
            assertTrue("around ${length(file)}", abs(length(file) - 4_000) < 300)
            assertTrue("heard after", loudness(file, 2_200, 2_800) > .1f); assertTrue("then quiet", loudness(file, 3_300, 3_800) < .05f)
        }
    }

    @Test fun captionsFollowTheVoiceAndTheCoverIsWhatTheVideoShows() {
        val clip = export(project(shown(picture(1080, 1920), 2_000)))
        fun said(motion: CaptionMotion): List<Int> {
            val section = filmed(clip, 2_000, 0, 2_000).let { one -> one.copy(takes = one.takes.map { it.copy(captions = listOf(Caption(0, 2_000, "MMMM WWWW", listOf(0, 1_000)))) }) }
            val file = export(project(section).copy(captionMotion = motion))
            // White points of the caption, early and late.
            return listOf(500L, 1_500L).map { at -> frame(file, at).let { b -> var n = 0; for (x in 0 until b.width step 3) for (y in b.height * 7 / 10 until b.height * 9 / 10 step 3) if (b.getPixel(x, y).let { Color.red(it) > 215 && Color.green(it) > 215 && Color.blue(it) > 215 }) n++; n } }
        }
        val (whole, same) = said(CaptionMotion.LINE)
        val (first, both) = said(CaptionMotion.REVEAL)
        val (one, other) = said(CaptionMotion.WORD)
        assertTrue("$whole $same", whole > 50 && abs(whole - same) < whole / 5)
        assertTrue("$first $both of $whole", first < whole * 3 / 4 && both > whole * 4 / 5)
        assertTrue("$one $other of $whole", one < whole * 3 / 4 && other < whole * 3 / 4)
        val video = project(filmed(clip, 2_000, 0, 2_000))
        val covers = Covers(InstrumentationRegistry.getInstrumentation().targetContext)
        val bare = runBlocking { covers.draw(video, Cover(1_000))!! }
        assertEquals(1080 to 1920, bare.width to bare.height)
        like(Color.RED, bare.at(.1f, .6f))
        assertFalse(runBlocking { covers.draw(video, Cover(1_000, "MMMM"))!! }.sameAs(bare))
    }

    @Test fun aStillPictureComesFromTheVideo() {
        val clip = export(project(shown(picture(1080, 1920), 2_000)))
        val to = file("jpg")
        assertTrue(runBlocking { Thumbs.still(filmed(clip, 2_000, 0, 2_000).take!!, 1_000, to) })
        like(Color.RED, android.graphics.BitmapFactory.decodeFile(to.path).at(.1f, .6f))
    }

    @Test fun aBrandShowsInTheFileAndInThePlayer() {
        val logo = file("png").also { file -> val b = Bitmap.createBitmap(200, 100, Bitmap.Config.ARGB_8888); b.eraseColor(Color.YELLOW); file.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        val project = project(shown(picture(1080, 1920), 2_000, text = "Hello there")).copy(dress = Dress(logo.path, Corner.RIGHT, 0x6D28D9))
        fun check(it: Bitmap) {
            like(Color.YELLOW, it.at(.9f, .055f)); like(Color.GREEN, it.at(.1f, .055f))
            // The colour of the brand, around the words.
            assertTrue((0..80).any { x -> (0..40).any { y -> it.at(x / 80f, .72f + .1f * y / 40).let { c -> abs(Color.red(c) - 0x6D) < 40 && abs(Color.green(c) - 0x28) < 40 && abs(Color.blue(c) - 0xD9) < 40 } } })
        }
        check(frame(export(project), 1_000)); check(still(project, 1_000))
        like(Color.YELLOW, frame(export(project.copy(dress = project.dress.copy(corner = Corner.LEFT))), 1_000).at(.1f, .055f))
    }

    @Test fun aLyingVideoIsWrittenLying() {
        val out = export(project(shown(picture(1600, 900), 1_000, text = "Hello there"), shown(picture(400, 1600), 1_000, Framing(1f, 0f, -1f))).copy(format = Format.HORIZONTAL))
        frame(out, 500).let { assertEquals("1920x1080", "${it.width}x${it.height}"); like(Color.RED, it.at(.05f, .5f)); like(Color.BLUE, it.at(.95f, .5f)); like(Color.GREEN, it.at(.2f, .03f)); assertTrue(white(it, .7f, .83f) > 60) }
        frame(out, 1_500).let { like(Color.GREEN, it.at(.5f, .3f)); like(Color.RED, it.at(.1f, .95f)) }
    }

    @Test fun onlyWhatIsBehindChanges() {
        val source = export(project(shown(picture(1080, 1920), 2_000), sounds = listOf(Sound(role = SoundRole.MUSIC, file = tone(2).path, lengthMs = 2_000))))
        val take = Take(kind = TakeKind.FILMED, file = source.path, lengthMs = length(source), keptMs = 2_000)
        // Somebody stands in the lower left quarter.
        val finder = PersonFinder { seen ->
            assertTrue("the top comes first", seen.getPixel(seen.width / 2, 4).let { Color.green(it) > 150 && Color.red(it) < 100 })
            val bytes = ByteBuffer.allocateDirect(seen.width * seen.height)
            for (y in 0 until seen.height) for (x in 0 until seen.width) bytes.put(if (x < seen.width / 2 && y > seen.height / 2) -1 else 0)
            Outline(seen.width, seen.height, bytes)
        }
        fun behind(backdrop: Backdrop, tint: Int? = null, place: File? = null) = file("mp4").also { to -> runBlocking { Exporter(context).behind(take, backdrop, tint, place, finder, to) { } } }
        val white = behind(Backdrop.WHITE)
        assertTrue("length ${length(white)}", abs(length(white) - 2_000) < 200)
        assertTrue("the sound stays", loudness(white, 300, 1_700) > .1f)
        frame(white, 1_000).let { assertEquals("1080x1920", "${it.width}x${it.height}"); like(Color.RED, it.at(.2f, .8f)); like(Color.WHITE, it.at(.8f, .8f)); like(Color.WHITE, it.at(.2f, .03f)); like(Color.WHITE, it.at(.2f, .3f)) }
        frame(behind(Backdrop.TINT, 0x6D28D9), 1_000).let { like(Color.rgb(0x6D, 0x28, 0xD9), it.at(.8f, .8f)); like(Color.RED, it.at(.2f, .8f)) }
        // Blurred: the straight edge of the green band is soft, and nothing of the person spreads around.
        frame(behind(Backdrop.BLUR), 1_000).let { like(Color.RED, it.at(.2f, .8f)); like(Color.BLUE, it.at(.95f, .8f)); it.at(.8f, .125f).let { c -> assertTrue("sharp: ${Integer.toHexString(c)}", Color.green(c) in 40..215 && Color.blue(c) in 40..215) } }
        frame(behind(Backdrop.PICTURE, place = picture(900, 900)), 1_000).let { like(Color.GREEN, it.at(.8f, .05f)); like(Color.BLUE, it.at(.8f, .3f)); like(Color.RED, it.at(.2f, .8f)) }
        // Used in a video, with the framing and the part of the original.
        val scene = Section(name = "s", takes = listOf(take.copy(startMs = 500, keptMs = 1_000, scene = Scene(white.path, Backdrop.WHITE))), takeId = take.id)
        val out = export(project(scene)); assertTrue(abs(length(out) - 1_000) < 200); like(Color.WHITE, frame(out, 500).at(.8f, .8f))
    }
}
