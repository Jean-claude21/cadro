package digital.kete.cadro

import android.Manifest
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.test.rule.GrantPermissionRule
import digital.kete.cadro.domain.Edit
import digital.kete.cadro.domain.Project
import digital.kete.cadro.domain.Section
import digital.kete.cadro.domain.SoundRole
import digital.kete.cadro.domain.Template
import digital.kete.cadro.features.finish.ExportState
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.File
import kotlin.math.abs

/** The whole way, with the emulator's camera: film, add, write, narrate, watch, export. */
class JourneyTest {
    @get:Rule(order = 0) val allowed: GrantPermissionRule = if (android.os.Build.VERSION.SDK_INT >= 33) GrantPermissionRule.grant(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS)
    else if (android.os.Build.VERSION.SDK_INT <= 28) GrantPermissionRule.grant(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO, Manifest.permission.WRITE_EXTERNAL_STORAGE) else GrantPermissionRule.grant(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
    @get:Rule(order = 1) val app = AppRule()
    private val ui get() = app.compose
    private fun only(): Project = app.projects().single()

    private fun length(file: String) = MediaMetadataRetriever().run { try { setDataSource(file); extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)!!.toLong() } finally { release() } }

    private fun picture(): Uri = File(app.app.cacheDir, "given.jpg").also { file ->
        val bitmap = Bitmap.createBitmap(1200, 900, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).apply { drawColor(Color.rgb(190, 120, 60)); drawCircle(600f, 450f, 300f, Paint().apply { color = Color.rgb(250, 230, 200) }) }
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
    }.let(Uri::fromFile)

    @Test fun fromNothingToASharedVideo() {
        app.start(settings = { it.copy(countdown = 3) })
        app.tap(R.string.home_film_now)
        repeat(2) { n ->
            app.see(R.string.film_touch_here, 20)
            app.shot("film-${n + 1}")
            app.tap(app.text(R.string.seconds_short, "3"))
            app.tap(R.string.film_touch_here)
            app.see(R.string.film_recording, 15)
            if (n == 0) app.shot("recording")
            app.see(R.string.film_kept, 15)
            if (n == 0) app.shot("kept")
            ui.onAllNodesWithText(app.text(R.string.film_next)).onFirst().performClick()
            ui.waitUntil(20_000) { only().filled.size == n + 1 }
        }
        app.tapIcon(R.string.film_leave)
        only().filled.forEach { section ->
            val take = section.take!!
            assertEquals(3_000L, take.keptMs)
            assertTrue("the take starts after the countdown: ${take.startMs}", take.startMs in 1_000..6_000)
            assertTrue("the file holds the take", length(take.file) >= take.startMs + take.keptMs - 100)
        }
        // A picture, brought by the importer: the phone's own picker cannot be driven here.
        runBlocking {
            val take = app.app.tools.importer.take(picture(), 2_000)!!
            app.app.tools.store.edit(only().id, Edit.AddSection(Section(name = "Picture", plannedMs = 2_000, takes = listOf(take), takeId = take.id)))
        }
        app.see("Picture")
        app.shot("video")
        app.tap(R.string.texts)
        val label = app.text(R.string.texts_of, only().sections[0].name)
        app.until { onAllNodesWithContentDescription(label).fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithContentDescription(label).performTextInput("Hello")
        ui.waitUntil(5_000) { only().sections[0].text == "Hello" }
        app.shot("texts")
        app.tap(R.string.sound)
        app.tap(R.string.sound_narrate)
        app.see(R.string.narrate_title)
        app.shot("narrate")
        ui.onNodeWithContentDescription(app.text(R.string.narrate_start)).performClick()
        app.see(R.string.film_stop, 20)
        app.shot("narrating")
        // It ends by itself with the video.
        app.see(R.string.keep, 40)
        app.shot("voice-kept")
        app.tapIcon(R.string.sound_listen)
        app.until(30) { onAllNodesWithText("0:02").fetchSemanticsNodes().isNotEmpty() }
        app.shot("voice-heard")
        assertEquals(null, only().sound(SoundRole.VOICE))
        app.tap(R.string.keep)
        ui.waitUntil(5_000) { only().sound(SoundRole.VOICE) != null }
        app.see(R.string.sound_your_voice)
        app.shot("sound")
        app.tap(R.string.sound_listen)
        app.until(20) { onAllNodesWithText("0:03", substring = true).fetchSemanticsNodes().isNotEmpty() }
        app.shot("play")
        app.tapIcon(R.string.close)
        app.tapIcon(R.string.video_export)
        app.see(R.string.export_start)
        app.shot("export")
        app.tap(R.string.export_start)
        app.see(R.string.exporting_title)
        app.shot("exporting")
        // Leaving the app does not stop it.
        app.device.pressHome()
        val end = System.currentTimeMillis() + 240_000
        while (app.app.tools.exports.state.value is ExportState.Running && System.currentTimeMillis() < end) Thread.sleep(500)
        val done = app.app.tools.exports.state.value
        assertTrue("$done", done is ExportState.Done)
        app.device.openNotification()
        app.device.wait(androidx.test.uiautomator.Until.hasObject(androidx.test.uiautomator.By.text(app.app.getString(R.string.notice_done))), 10_000)
        app.shot("notification")
        app.device.findObject(androidx.test.uiautomator.By.text(app.app.getString(R.string.notice_done))).click()
        app.see(R.string.export_done_title, 20)
        app.shot("done")
        val export = only().export!!
        app.app.contentResolver.openFileDescriptor(export.uri.toUri(), "r")!!.use { opened ->
            MediaMetadataRetriever().run {
                setDataSource(opened.fileDescriptor)
                assertTrue(abs(extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)!!.toLong() - 8_000) < 300)
                // As shown, whichever way the encoder wrote it.
                assertEquals("1080x1920", getFrameAtTime(0)!!.run { "${width}x$height" })
                assertEquals("yes", extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO))
                release()
            }
        }
        app.app.contentResolver.delete(export.uri.toUri(), null, null)
    }

    @Test fun continueKeepsWhatHappenedSinceThePlannedTime() {
        app.start(settings = { it.copy(countdown = 3) })
        app.tap(R.string.home_film_now)
        app.see(R.string.film_touch_here, 20)
        app.tap(app.text(R.string.seconds_short, "3"))
        app.tap(R.string.film_touch_here)
        app.see(R.string.film_kept, 25)
        Thread.sleep(1_500)
        app.tap(R.string.film_continue)
        app.see(R.string.film_over)
        app.shot("over")
        Thread.sleep(1_500)
        app.tap(R.string.film_stop)
        app.see(R.string.film_kept, 15)
        app.shot("over-kept")
        app.tapIcon(R.string.film_leave)
        ui.waitUntil(20_000) { only().filled.size == 1 }
        val section = only().filled.single()
        val take = section.take!!
        assertEquals(3_000L, section.plannedMs)
        assertTrue("three seconds planned, one and a half waiting, one and a half more: ${take.keptMs}", take.keptMs in 5_800..15_000)
        assertTrue("the file holds all of it", length(take.file) >= take.startMs + take.keptMs - 100)
    }

    @Test fun cancellingAnExportLeavesNothing() {
        app.start {
            val sections = (1..4).map { n -> val take = app.app.tools.importer.take(picture(), 10_000)!!; Section(name = "Picture $n", plannedMs = 10_000, takes = listOf(take), takeId = take.id) }
            add(Project(title = "Long", createdAt = 1, sections = sections))
        }
        fun files() = app.app.filesDir.walk().plus(app.app.cacheDir.walk()).filter { it.isFile && it.extension == "mp4" }.map { it.name }.toSet()
        val before = files()
        app.tap("Long")
        app.tapIcon(R.string.video_export)
        app.tap(R.string.export_start)
        app.see(R.string.exporting_title)
        app.tap(R.string.exporting_cancel)
        ui.waitUntil(20_000) { app.app.tools.exports.state.value !is ExportState.Running }
        app.see(R.string.export_start)
        assertEquals(before, files())
        assertEquals(null, only().export)
    }

    @Test fun aCutTakeIsSaidAndTheRestIsKept() {
        app.start(settings = { it.copy(countdown = 3) }) { add(Template.shipped.first().start(true, "en", 0)) }
        app.tap(R.string.home_continue)
        app.tap(R.string.film_touch_here)
        app.see(R.string.film_recording, 20)
        app.scenario!!.moveToState(Lifecycle.State.CREATED)
        app.scenario!!.moveToState(Lifecycle.State.RESUMED)
        app.see(R.string.film_cut_title, 20)
        app.shot("cut")
        assertEquals(0, only().filled.size)
        app.tap(R.string.film_cut_again)
        app.see(R.string.film_recording, 20)
        app.see(R.string.film_kept, 90)
        ui.onAllNodesWithText(app.text(R.string.film_next)).onFirst().performClick()
        ui.waitUntil(20_000) { only().filled.size == 1 }
        assertNotNull(only().filled.single().take)
    }

    @Test fun aVideoBecomesATemplate() {
        app.start { add(Project(title = "Mine", createdAt = 0, sections = listOf(Section(name = "One", tip = "Close", text = "Hi"), Section(name = "Two")))) }
        app.tap("Mine")
        app.tapIcon(R.string.video_options)
        app.tap(R.string.options_template)
        app.see(R.string.template_name)
        app.shot("template")
        app.tapIcon(R.string.template_keep_texts)
        app.tap(R.string.template_save)
        app.see(R.string.templates_mine); ui.waitForIdle(); Thread.sleep(400) // the page has faded in
        ui.onNode(hasText("Mine") and hasClickAction()).performClick()
        app.see("Close")
    }
}
