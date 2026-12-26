package digital.kete.cadro

import android.content.Intent
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import digital.kete.cadro.domain.Part
import digital.kete.cadro.domain.SECOND
import digital.kete.cadro.domain.Step
import digital.kete.cadro.domain.Template
import digital.kete.cadro.domain.Words
import digital.kete.cadro.features.templates.TEMPLATE_TYPE
import digital.kete.cadro.features.templates.fileOf
import digital.kete.cadro.features.templates.templateIn
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** From a text, an idea or a template that was sent, to a video ready to be filmed. */
class PrepareTest {
    @get:Rule val app = AppRule()
    private fun field(id: Int) = app.compose.onNodeWithContentDescription(app.text(id))

    @Test fun aRequestBecomesAVideoAndStaysReadable() {
        app.start()
        app.tap(R.string.import_title); app.see(R.string.import_paste)
        field(R.string.import_text).performTextInput("Aqua bottle\nLength: 20 to 30 seconds maximum\n- Open it with one hand\n- Fill it at the tap\n\"It stays cold all day long\"\nDo not show other brands\n#aqua")
        app.see(R.string.import_create); app.see(R.string.import_understood); app.shot("understood")
        field(R.string.options_name).performTextReplacement("My bottle")
        app.tap(R.string.import_create)
        app.compose.waitUntil(8_000) { app.projects().size == 1 }
        val made = app.projects().single()
        assertEquals("My bottle", made.title); assertEquals(listOf("Open it with one hand", "Fill it at the tap"), made.sections.map { it.name })
        assertEquals(30, made.brief!!.maxSeconds); assertEquals(listOf("It stays cold all day long"), made.brief!!.say); assertEquals(30 * SECOND, made.sections.sumOf { it.plannedMs })
        app.tapIcon(R.string.video_options); app.tap(R.string.brief); app.see(R.string.brief_avoid); app.see("Do not show other brands"); app.shot("request")
    }

    @Test fun aTextSharedByAnotherAppIsRead() {
        app.start()
        app.scenario!!.onActivity { it.startActivity(Intent(it, MainActivity::class.java).setAction(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "Intro | 4 s | Close | Hi | Hello all\nEnd | 6 s | Far | | ")) }
        app.see(R.string.import_understood); app.see("Intro"); app.tap(R.string.import_create)
        app.compose.waitUntil(8_000) { app.projects().size == 1 }
        app.projects().single().sections.let { all -> assertEquals(listOf("Intro", "End"), all.map { it.name }); assertEquals("Hello all", all[0].script); assertEquals("Hi", all[0].text); assertEquals(4 * SECOND, all[0].plannedMs) }
    }

    @Test fun anIdeaIsKeptCorrectedAndFilmed() {
        app.start()
        app.tapIcon(R.string.ideas); app.see(R.string.ideas_empty)
        field(R.string.ideas_new).performTextInput("First the door, then the garden"); app.tap(R.string.ideas_keep)
        app.see("First the door, then the garden")
        app.scenario!!.recreate()
        app.see("First the door, then the garden"); app.shot("list")
        app.compose.onAllNodes(hasText("First the door, then the garden") and hasClickAction()).onFirst().performClick()
        field(R.string.ideas_one).performTextReplacement("First the door, then the garden, finally the sea")
        app.compose.waitUntil(5_000) { runBlocking { app.app.tools.store.ideas.first() }.single().text.endsWith("sea") }
        app.shot("one"); app.device.pressBack()
        // The sheet may still be there: its button does the same.
        app.compose.onAllNodesWithText(app.text(R.string.ideas_film)).onLast().performClick()
        app.compose.waitUntil(8_000) { app.projects().size == 1 }
        assertEquals(listOf("The door", "The garden", "The sea"), app.projects().single().sections.map { it.name })
        assertEquals("the idea stays", 1, runBlocking { app.app.tools.store.ideas.first() }.size)
    }

    @Test fun aTemplateTravelsAndAStrangeFileChangesNothing() {
        val mine = Template("mine", Words.same("Mine: 1/2"), listOf(Step(Words.same("Hello"), Words.same("Smile"), seconds = 4, script = Words.same("Hi you"), place = Words.same("Door"), part = Part.START), Step(Words.same("Bye"), seconds = 6)), mine = true)
        app.start()
        val uri = fileOf(app.app, mine, "Mine: 1/2")
        assertTrue("$uri", uri.lastPathSegment!!.endsWith(".cadro"))
        app.scenario!!.onActivity { it.startActivity(Intent(it, MainActivity::class.java).setAction(Intent.ACTION_VIEW).setDataAndType(uri, TEMPLATE_TYPE)) }
        app.see(R.string.template_use); app.shot("received")
        val kept = runBlocking { app.app.tools.store.templates.first() }.single()
        assertEquals(mine.copy(id = kept.id), kept)
        File(app.app.cacheDir, "shared/strange.cadro").writeText("{\"hello\": 1}")
        val strange = uri.buildUpon().path("/shared/strange.cadro").build()
        assertNull(runBlocking { templateIn(app.app, strange) })
        app.scenario!!.onActivity { it.startActivity(Intent(it, MainActivity::class.java).setAction(Intent.ACTION_VIEW).setDataAndType(strange, TEMPLATE_TYPE)) }
        Thread.sleep(1_500)
        assertEquals(1, runBlocking { app.app.tools.store.templates.first() }.size)
    }
}
