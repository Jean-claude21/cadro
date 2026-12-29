package digital.kete.cadro

import android.Manifest
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.core.net.toUri
import androidx.test.rule.GrantPermissionRule
import digital.kete.cadro.domain.Dressing
import digital.kete.cadro.domain.Part
import digital.kete.cadro.domain.Project
import digital.kete.cadro.domain.SECOND
import digital.kete.cadro.domain.Section
import digital.kete.cadro.domain.Step
import digital.kete.cadro.domain.Template
import digital.kete.cadro.domain.Transition
import digital.kete.cadro.domain.Words
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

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
        app.tapFirst(hasText("S1") and hasClickAction())
        app.see(R.string.section_part); app.shot("section"); app.pressBack()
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
            app.tapFirst(hasText(app.text(R.string.film_next)))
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
        app.tapFirst(hasText("Place") and hasClickAction())
        app.tap(R.string.library); app.tap(R.string.library_pictures); app.see("Shot"); app.tap("Shot"); app.shot("library"); app.tap(R.string.library_use)
        app.compose.waitUntil(5_000) { app.projects().first { it.id == "to" }.isComplete }
        val take = app.projects().first { it.id == "to" }.sections[0].take!!
        runBlocking { app.app.tools.store.delete("from"); app.app.tools.store.clean(0) }
        assertTrue(File(take.file).exists())
    }

    @Test fun aListOfNamesBecomesASeries() {
        val step = Step(Words.same("Show [name]"), seconds = 2)
        app.start(settings = { it.copy(countdown = 3) }) { save(Template("mine", Words.same("Weekly bag"), listOf(step), mine = true, look = Dressing(Transition.FADE))) }
        app.tap(R.string.tab_templates); app.tap("Weekly bag"); app.see(R.string.series_several); app.shot("template"); app.tap(R.string.series_several)
        app.compose.onNodeWithContentDescription(app.text(R.string.series_names)).performTextInput("Red bag\n- Blue bag\nred bag")
        app.see(app.app.resources.getQuantityString(R.plurals.series_repeated, 1, 1)); app.shot("new-series")
        app.tap(app.app.resources.getQuantityString(R.plurals.series_create, 2, 2))
        app.see("Blue bag"); app.shot("series")
        assertEquals(listOf("Show Red bag", "Show Blue bag"), app.projects().sortedBy { it.createdAt }.map { it.sections.single().name })
        assertTrue(app.projects().all { it.transition == Transition.FADE })
        app.tap(R.string.series_film); app.tap(R.string.batch_start)
        repeat(2) { n ->
            app.see(app.text(R.string.film_progress, n + 1, 2), 25); app.see(R.string.film_touch_here, 25)
            app.tap(R.string.film_touch_here); app.see(R.string.film_kept, 30)
            app.tapFirst(hasText(app.text(R.string.film_next)))
        }
        // Back on the page of the series, everything comes out.
        val all = app.app.resources.getQuantityString(R.plurals.series_export, 2, 2)
        app.see(all, 25); app.shot("filmed"); app.tap(all)
        app.compose.waitUntil(240_000) { app.projects().all { it.export != null } }
        app.shot("exported")
        val files = app.projects().map { it.export!!.uri }
        assertEquals(2, files.toSet().size)
        app.tapIcon(R.string.back); app.see("Weekly bag"); app.shot("home")
        files.forEach { app.app.contentResolver.delete(it.toUri(), null, null) }
    }
}
