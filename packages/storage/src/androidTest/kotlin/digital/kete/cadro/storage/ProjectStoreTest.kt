package digital.kete.cadro.storage

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import digital.kete.cadro.domain.Edit
import digital.kete.cadro.domain.Project
import digital.kete.cadro.domain.Section
import digital.kete.cadro.domain.Take
import digital.kete.cadro.domain.TakeKind
import digital.kete.cadro.domain.Template
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class ProjectStoreTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var media: MediaFiles
    private lateinit var store: ProjectStore

    @Before fun open() {
        media = MediaFiles(File(context.cacheDir, "store-test").apply { deleteRecursively() })
        store = ProjectStore.inMemory(context, media)
    }

    @After fun close() = store.close()

    private fun file() = media.create("mp4").apply { writeText("video"); File("$path.thumb.jpg").writeText("thumb") }
    private fun take(file: File) = Take(kind = TakeKind.FILMED, file = file.path, lengthMs = 5_000, keptMs = 5_000)

    @Test fun quickEditsAreAllKept() = runBlocking {
        val id = store.add(Project(title = "A", createdAt = 0)).id
        (1..30).map { n -> async { store.edit(id, Edit.AddSection(Section(name = "$n"))) } }.awaitAll()
        assertEquals(30, store.get(id)!!.sections.size)
        assertNull(store.edit("unknown", Edit.Rename("x")))
    }

    @Test fun deletingASectionIsUndoneWithItsTake() = runBlocking {
        val kept = file()
        val id = store.add(Project(title = "A", createdAt = 0, sections = listOf(Section(id = "s", name = "S")))).id
        store.edit(id, Edit.AddTake("s", take(kept)))
        store.edit(id, Edit.RemoveSection("s"))
        store.clean(minAgeMs = 0)
        assertTrue("the undo still needs the file", kept.exists())
        assertEquals(kept.path, store.undo(id)!!.section("s")!!.take!!.file)
    }

    @Test fun filesLiveWhileAProjectNeedsThem() = runBlocking {
        val shared = file()
        val lost = file()
        val id = store.add(Project(title = "A", createdAt = 0, sections = listOf(Section(id = "s", name = "S")))).id
        store.edit(id, Edit.AddTake("s", take(shared)))
        val copy = store.duplicate(id, "B")!!
        store.delete(id)
        store.clean(minAgeMs = 0)
        assertTrue(shared.exists() && File("${shared.path}.thumb.jpg").exists())
        assertFalse(lost.exists() || File("${lost.path}.thumb.jpg").exists())
        store.delete(copy.id)
        store.clean(minAgeMs = 0)
        assertFalse(shared.exists())
    }

    @Test fun oldTakesFreeSpace() = runBlocking {
        val old = file()
        val chosen = file()
        val id = store.add(Project(title = "A", createdAt = 0, sections = listOf(Section(id = "s", name = "S")))).id
        store.edit(id, Edit.AddTake("s", take(old)))
        store.edit(id, Edit.AddTake("s", take(chosen)))
        assertTrue(store.dropOldTakes() > 0)
        assertFalse(old.exists())
        assertTrue(chosen.exists())
    }

    @Test fun templatesAreKept() = runBlocking {
        val mine = Template.from(Template.shipped.first().start(true, "fr", 0), "Mine", keepTips = true, keepTexts = true)
        store.save(mine)
        assertEquals(mine, store.templates.first().single())
        store.deleteTemplate(mine.id)
        assertTrue(store.templates.first().isEmpty())
    }
}
