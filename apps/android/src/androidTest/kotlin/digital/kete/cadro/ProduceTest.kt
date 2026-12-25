package digital.kete.cadro

import android.Manifest
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.core.net.toUri
import androidx.test.rule.GrantPermissionRule
import digital.kete.cadro.domain.Part
import digital.kete.cadro.domain.Project
import digital.kete.cadro.domain.SECOND
import digital.kete.cadro.domain.Section
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.File
import kotlinx.coroutines.runBlocking

/** Several versions, several videos in one session, shots used twice. */
class ProduceTest {
    @get:Rule(order = 0) val allowed: GrantPermissionRule = if (android.os.Build.VERSION.SDK_INT >= 33) GrantPermissionRule.grant(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS)
    else if (android.os.Build.VERSION.SDK_INT <= 28) GrantPermissionRule.grant(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO, Manifest.permission.WRITE_EXTERNAL_STORAGE) else GrantPermissionRule.grant(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
    @get:Rule(order = 1) val app = AppRule()

    private fun full(name: String, tone: Int, part: Part = Part.CORE): Section = runBlocking {
        val file = File(app.app.cacheDir, "$name.jpg").also { f -> f.outputStream().use { Bitmap.createBitmap(540, 960, Bitmap.Config.ARGB_8888).apply { eraseColor(tone) }.compress(Bitmap.CompressFormat.JPEG, 90, it) } }
        val take = app.app.tools.importer.take(Uri.fromFile(file), SECOND)!!
        Section(name = name, plannedMs = SECOND, part = part, takes = listOf(take), takeId = take.id)
    }
    private fun empty(id: String, place: String) = Section(id = id, name = id, plannedMs = 2 * SECOND, place = place)

    @Test fun everyVersionComesOut() {
        app.start { add(Project(title = "Many", createdAt = 1, sections = listOf(full("S1", Color.RED, Part.START), full("S2", Color.GREEN, Part.START), full("Core", Color.GRAY), full("E1", Color.BLUE, Part.END), full("E2", Color.YELLOW, Part.END)))) }
        app.tap("Many")
        app.see(app.app.resources.getQuantityString(R.plurals.versions, 4, 4)); app.shot("video")
        app.compose.onAllNodes(hasText("S1") and hasClickAction()).onFirst().performClick()
        app.see(R.string.section_part); app.shot("section"); app.device.pressBack()
        app.tapIcon(R.string.video_play); app.see(app.text(R.string.version_n, 1, 4)); app.tapIcon(R.string.version_next); app.see(app.text(R.string.version_n, 2, 4)); app.shot("play"); app.tapIcon(R.string.close)
        app.tapIcon(R.string.video_export); app.see(R.string.part_ends); app.shot("export")
        app.tap(app.app.resources.getQuantityString(R.plurals.export_versions, 4, 4))
        app.see(app.app.resources.getQuantityString(R.plurals.export_done_many, 4, 4), 240); app.shot("done")
        val made = app.projects().single().let { listOf(it.export!!) + it.exports }
        assertEquals(listOf("S1, E1", "S1, E2", "S2, E1", "S2, E2"), made.map { it.name })
        assertEquals(4, made.map { it.uri }.toSet().size)
        made.forEach { app.app.contentResolver.delete(it.uri.toUri(), null, null) }
    }

    @Test fun aSessionFillsTwoVideosByPlace() {
        app.start(settings = { it.copy(countdown = 3) }) {
            add(Project(id = "v1", title = "First", createdAt = 1, sections = listOf(empty("Red", "Table"), empty("Blue", "Window"))))
            add(Project(id = "v2", title = "Second", createdAt = 2, sections = listOf(empty("Green", "table"))))
        }
        app.tap(R.string.home_new); app.tap(R.string.batch)
        app.see(app.app.resources.getQuantityString(R.plurals.batch_setups, 2, 2)); app.shot("session")
        app.tap(R.string.batch_start)
        repeat(3) { n ->
            app.see(app.text(R.string.film_progress, n + 1, 3), 25); app.see(R.string.film_touch_here, 25)
            if (n == 0) app.shot("filming")
            app.tap(R.string.film_touch_here); app.see(R.string.film_kept, 30)
            app.compose.onAllNodesWithText(app.text(R.string.film_next)).onFirst().performClick()
        }
        app.see(R.string.batch_none, 25)
        app.projects().forEach { project -> assertTrue(project.title, project.isComplete); assertEquals(project.sections.size, project.sections.sumOf { it.takes.size }) }
    }

    @Test fun aShotServesInAnotherVideoAndSurvivesItsOwn() {
        app.start {
            add(Project(id = "from", title = "Source", createdAt = 1, sections = listOf(full("Shot", Color.CYAN))))
            add(Project(id = "to", title = "Target", createdAt = 2, sections = listOf(empty("Place", ""))))
        }
        app.tap("Target")
        app.compose.onAllNodes(hasText("Place") and hasClickAction()).onFirst().performClick()
        app.tap(R.string.library); app.tap(R.string.library_pictures); app.see("Shot"); app.tap("Shot"); app.shot("library"); app.tap(R.string.library_use)
        app.compose.waitUntil(5_000) { app.projects().first { it.id == "to" }.isComplete }
        val take = app.projects().first { it.id == "to" }.sections[0].take!!
        runBlocking { app.app.tools.store.delete("from"); app.app.tools.store.clean(0) }
        assertTrue(File(take.file).exists())
    }
}
