package digital.kete.cadro

import android.Manifest
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.core.net.toUri
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import digital.kete.cadro.domain.Backdrop
import digital.kete.cadro.domain.Brand
import digital.kete.cadro.domain.Brief
import digital.kete.cadro.domain.Direction
import digital.kete.cadro.domain.Dress
import digital.kete.cadro.domain.Edit
import digital.kete.cadro.domain.Format
import digital.kete.cadro.domain.Pace
import digital.kete.cadro.domain.Project
import digital.kete.cadro.domain.SECOND
import digital.kete.cadro.domain.Section
import digital.kete.cadro.domain.Take
import digital.kete.cadro.domain.TakeKind
import digital.kete.cadro.domain.Timeline
import digital.kete.cadro.domain.Transition
import digital.kete.cadro.domain.apply
import digital.kete.cadro.exports.ExportState
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** A video is dressed, checked against what was asked for, and delivered. */
class FinishTest {
    @get:Rule(order = 0) val allowed: GrantPermissionRule = if (android.os.Build.VERSION.SDK_INT <= 28) GrantPermissionRule.grant(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO, Manifest.permission.WRITE_EXTERNAL_STORAGE)
    else GrantPermissionRule.grant(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
    @get:Rule(order = 1) val app = AppRule()
    private val ui get() = app.compose
    private val tools get() = app.app.tools
    private fun only() = app.projects().single()
    private fun brands() = runBlocking { tools.store.brands.first() }
    private fun field(id: Int) = ui.onNodeWithContentDescription(app.text(id))

    private fun video(person: Boolean): Take = runBlocking {
        val picture = if (person) InstrumentationRegistry.getInstrumentation().context.assets.open("person.jpg").use(BitmapFactory::decodeStream)
        else Bitmap.createBitmap(540, 960, Bitmap.Config.ARGB_8888).also { Canvas(it).drawColor(0xFF7A8C6E.toInt()) }
        val file = File(app.app.cacheDir, "source.jpg").also { to -> to.outputStream().use { picture.compress(Bitmap.CompressFormat.JPEG, 92, it) } }
        val still = tools.importer.take(Uri.fromFile(file), 2 * SECOND)!!.copy(drift = false)
        val out = tools.media.create("mp4")
        tools.exporter.export(Timeline.of(Project(title = "s", createdAt = 0, sections = listOf(Section(name = "s", takes = listOf(still), takeId = still.id)))), out) { }
        Take(kind = TakeKind.FILMED, file = out.path, lengthMs = 2 * SECOND, keptMs = 2 * SECOND).also { digital.kete.cadro.media.Thumbs.write(it) }
    }

    private fun section(name: String, take: Take, text: String = "") = Section(name = name, plannedMs = take.keptMs, takes = listOf(take), takeId = take.id, text = text)

    @Test fun aBrandIsCreatedDressesItsVideosAndGoesWithoutThem() {
        app.start()
        app.tapIcon(R.string.brands); app.see(R.string.brands_empty); app.shot("empty")
        app.tap(R.string.brand_new); field(R.string.brand_name).performTextInput("Aqua"); app.tap(R.string.brand_create)
        app.see(R.string.brand_look)
        app.tapLabel("#1C4ED8")
        ui.waitUntil(5_000) { brands().single().dress.tint == 0x1C4ED8 }
        app.shot("brand")
        app.tap(R.string.brand_film); app.see(R.string.sections)
        ui.waitUntil(8_000) { app.projects().size == 1 }
        assertEquals(brands().single().id, only().brandId); assertEquals(0x1C4ED8, only().dress.tint)
        app.tapIcon(R.string.back); app.see(R.string.brand_all); app.shot("home")
        app.tap("Aqua"); app.tapIcon(R.string.brands); app.tap("Aqua"); app.see(R.string.brand_videos)
        app.tapIcon(R.string.brand_delete); app.tap(R.string.delete)
        ui.waitUntil(5_000) { brands().isEmpty() }
        assertNull(only().brandId); assertEquals("the look stays", 0x1C4ED8, only().dress.tint)
    }

    @Test fun correctionsAreNotedTickedAndRemembered() {
        val take = video(false)
        app.start { add(Project(title = "Film", createdAt = 1, sections = listOf(section("One", take)))) }
        app.tap("Film"); app.tapIcon(R.string.video_options); app.tap(R.string.asks); app.see(R.string.asks_empty)
        field(R.string.asks_new).performTextInput("- Shorter start\n- Logo larger"); app.tap(R.string.asks_add)
        app.see("Shorter start"); app.see("Logo larger")
        app.tapIcon(R.string.asks_mark, "Shorter start"); app.see(R.string.asks_done); app.shot("list")
        assertEquals(listOf(true, false), only().asks.map { it.done })
        app.tapIcon(R.string.back); app.tapIcon(R.string.video_export); app.see(R.string.control)
        app.tapFirst(hasText("1 correction to do")); app.see("Logo larger")
    }

    @Test fun theVideoIsComparedWithTheRequest() {
        val take = video(false)
        val brief = Brief("", minSeconds = 20, maxSeconds = 30, say = listOf("It stays cold all day long", "Now in three colours"))
        app.start { add(Project(title = "Film", createdAt = 1, brief = brief, sections = listOf(section("One", take, "It stays cold, all day long!")))) }
        app.tap("Film"); app.tapIcon(R.string.video_export)
        app.see(R.string.control_length_under); app.see(R.string.control_said); app.see(R.string.control_unsure); app.shot("control")
        // Nothing blocks.
        app.see(R.string.export_start)
    }

    @Test fun aLyingVideoLeavesWithItsNumberAndItsBrand() {
        val take = video(false)
        val brand = Brand(name = "Aqua", dress = Dress(tint = 0x1C4ED8))
        app.start { save(brand); add(Project(title = "Film", createdAt = 1, sections = listOf(section("One", take, "Hello"), section("Two", take.copy(id = "2")))).apply(Edit.SetBrand(brand))) }
        app.tap("Film"); app.tapIcon(R.string.video_options); app.tap(R.string.format_horizontal); app.see(R.string.format_text); app.shot("options"); app.pressBack()
        app.tap(R.string.transition); app.tap(R.string.transition_fade); app.shot("transition"); app.pressBack()
        ui.waitUntil(5_000) { only().format == Format.HORIZONTAL && only().transition == Transition.FADE }
        repeat(2) { n ->
            runBlocking { tools.exports.start(only(), true) }
            ui.waitUntil(90_000) { only().history.size == n + 1 }
            ui.waitUntil(5_000) { tools.exports.state.value is ExportState.Done }
            Thread.sleep(300)
        }
        val made = only().history
        assertEquals(listOf(2, 1), made.map { it.delivery })
        val names = made.map { one -> app.app.contentResolver.query(one.uri.toUri(), arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } ?: one.uri }
        assertTrue("$names", names[0].startsWith("Aqua - Film - V2") && names[1].startsWith("Aqua - Film - V1"))
        MediaMetadataRetriever().run {
            setDataSource(app.app, made[0].uri.toUri())
            val frame = getFrameAtTime(500_000, MediaMetadataRetriever.OPTION_CLOSEST)!!; release()
            assertTrue("${frame.width}x${frame.height}", frame.width > frame.height)
        }
        app.tapIcon(R.string.video_options); app.tap(R.string.asks); app.see(R.string.deliveries); app.shot("deliveries")
    }

    @Test fun whatIsBehindSomebodyChangesAndComesBack() {
        val take = video(true)
        app.start { add(Project(title = "Film", createdAt = 1, sections = listOf(section("One", take)))) }
        open(); app.shot("before")
        app.tap(R.string.behind_blur)
        ui.waitUntil(150_000) { only().sections[0].take!!.scene != null }
        val scene = only().sections[0].take!!.scene!!
        assertEquals(Backdrop.BLUR, scene.backdrop); assertTrue(File(scene.file).length() > 0 && File(take.file).exists())
        app.see(R.string.behind_none); app.shot("blurred")
        app.tap(R.string.behind_white); ui.waitUntil(150_000) { only().sections[0].take!!.scene?.backdrop == Backdrop.WHITE }
        app.see(R.string.behind_none); app.shot("white")
        // The place behind is white, and the person is still there.
        val corner = corner(only().sections[0].take!!.shownFile)
        assertTrue("the corner is $corner", corner > 225 && corner > corner(take.file) + 15)
        val face = middle(only().sections[0].take!!.shownFile)
        assertTrue("the face went from ${middle(take.file)} to $face", kotlin.math.abs(face - middle(take.file)) < 25)
        app.tap(R.string.behind_none); ui.waitUntil(5_000) { only().sections[0].take!!.scene == null }
        assertEquals(take.file, only().sections[0].take!!.shownFile)
    }

    @Test fun withoutAnybodyNothingChanges() {
        val take = video(false)
        app.start { add(Project(title = "Film", createdAt = 1, sections = listOf(section("One", take)))) }
        open(); app.tap(R.string.behind_blur)
        app.see(R.string.behind_nobody, 60); app.shot("nobody")
        assertNull(only().sections[0].take!!.scene)
    }

    /** How light a small square of a video is, from 0 to 255. */
    private fun light(file: String, x: Float, y: Float): Int = MediaMetadataRetriever().run {
        setDataSource(file)
        val frame = getFrameAtTime(500_000, MediaMetadataRetriever.OPTION_CLOSEST)!!; release()
        (0 until 400).map { frame.getPixel((frame.width * x).toInt() + it % 20, (frame.height * y).toInt() + it / 20).let { p -> ((p shr 16 and 255) + (p shr 8 and 255) + (p and 255)) / 3 } }.average().toInt()
    }
    private fun corner(file: String) = light(file, .03f, .03f)
    private fun middle(file: String) = light(file, .47f, .25f)

    private fun open() {
        app.tap("Film")
        app.tapFirst(hasText("One") and hasClickAction())
        app.tap(R.string.section_adjust); app.tap(R.string.behind); app.see(R.string.behind_text)
    }

    @Test fun aLyingVideoIsFilmedLying() {
        app.start(settings = { it.copy(countdown = 3) }) { add(Project(title = "Lying", createdAt = 1, format = Format.HORIZONTAL, sections = listOf(Section(name = "One", plannedMs = 2 * SECOND, tip = "Stay close")))) }
        app.tap("Lying"); app.tap(R.string.video_film)
        app.see(R.string.film_touch_here, 25); app.shot("ready")
        assertTrue("the screen lies", app.device.displayWidth > app.device.displayHeight)
        app.tap(R.string.film_touch_here); app.see(R.string.film_recording, 30); app.shot("recording")
        app.see(R.string.film_kept, 30); app.shot("kept")
        app.pressBack()
        ui.waitUntil(15_000) { only().sections[0].take != null }
        ui.waitUntil(10_000) { app.device.displayWidth < app.device.displayHeight }
        MediaMetadataRetriever().run {
            setDataSource(only().sections[0].take!!.file)
            val frame = getFrameAtTime(500_000, MediaMetadataRetriever.OPTION_CLOSEST)!!; release()
            assertTrue("${frame.width}x${frame.height}", frame.width > frame.height)
            // The place filmed by the phone's test camera stands: its sky is above its ground.
            File(InstrumentationRegistry.getArguments().getString("additionalTestOutputDir") ?: app.app.cacheDir.path, "FinishTest.lying.file.png").apply { parentFile!!.mkdirs() }.outputStream().use { frame.compress(Bitmap.CompressFormat.PNG, 90, it) }
        }
        assertNotNull(only().sections[0].take)
    }

    private fun AppRule.tapLabel(label: String) = compose.onNodeWithContentDescription(label).performScrollTo().performClick()

    @Test fun aPassageHasItsOwnTransition() {
        val take = video(false)
        app.start { add(Project(title = "Film", createdAt = 1, sections = listOf(section("One", take), section("Two", take.copy(id = "2")), section("Three", take.copy(id = "3"))))) }
        app.tap("Film"); app.tap(R.string.transition); app.shot("everywhere")
        app.tap(R.string.transition_whip); ui.waitUntil(5_000) { only().transition == Transition.WHIP }; app.shot("whip")
        app.tap(R.string.transition_up); app.tap(R.string.transition_strong); app.tapIcon(R.string.transition_longer)
        ui.waitUntil(5_000) { only().pace == Pace(600, 150, Direction.UP) }
        app.tap(app.text(R.string.transition_passage, 2, 3)); app.tap(R.string.transition_iris)
        ui.waitUntil(5_000) { only().sections.last().arrival?.kind == Transition.IRIS && only().transition == Transition.WHIP }; app.shot("passage")
        app.tapIcon(R.string.back); app.see(R.string.transition_iris); app.shot("sections")
    }

    @Test fun aSectionIsSlowedHeldCutAndSentApart() {
        val take = video(false)
        app.start { add(Project(title = "Film", createdAt = 1, sections = listOf(section("One", take), section("Two", take.copy(id = "2"))))) }
        app.tap("Film"); app.tapFirst(hasText("One") and hasClickAction()); app.tap(R.string.section_adjust); app.tap(R.string.rework); app.shot("rework")
        app.tap(R.string.rework_hold); ui.waitUntil(20_000) { only().sections[0].take!!.hold?.let { File(it.file).length() > 0 } == true }; app.shot("held")
        app.tap(R.string.rework_unhold); ui.waitUntil(5_000) { only().sections[0].take!!.hold == null }
        app.tap(app.text(R.string.rework_times, "0.5")); ui.waitUntil(5_000) { only().sections[0].take!!.speed == 50 }; app.shot("slow")
        val whole = only().totalMs
        app.tap(R.string.rework_split)
        ui.waitUntil(5_000) { only().sections.size == 3 }
        assertEquals(whole, only().totalMs); app.see(app.text(R.string.rework_second, "One")); app.shot("cut")
        app.tapIcon(R.string.video_export); app.tap(R.string.pieces_go)
        app.see(app.app.resources.getQuantityString(R.plurals.pieces_done, 3, 3), 180); app.shot("apart")
        assertTrue("a delivery is the whole video", only().history.isEmpty())
    }

    @Test fun aCoverIsSavedFromTheVideo() {
        app.start { add(Project(title = "Film", createdAt = 1, sections = listOf(section("One", video(true))))) }
        app.tap("Film"); app.tapIcon(R.string.video_export); app.tap(R.string.export_start); app.see(R.string.export_done_title, 180)
        app.tap(R.string.post); app.tap(R.string.cover); app.see(R.string.cover_save, 20)
        ui.onNode(hasText(app.text(R.string.cover_title)) and hasSetTextAction()).performTextInput("Ready")
        ui.waitUntil(5_000) { only().cover?.text == "Ready" }; app.shot("cover")
        app.tap(R.string.cover_save); app.see(R.string.cover_saved, 30)
        assertEquals("the video is untouched", 1, only().history.size)
    }
}
