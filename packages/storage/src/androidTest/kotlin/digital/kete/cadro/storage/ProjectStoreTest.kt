package digital.kete.cadro.storage

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import digital.kete.cadro.domain.Brand
import digital.kete.cadro.domain.Dress
import digital.kete.cadro.domain.Dressing
import digital.kete.cadro.domain.Edit
import digital.kete.cadro.domain.Format
import digital.kete.cadro.domain.Idea
import digital.kete.cadro.domain.Project
import digital.kete.cadro.domain.Section
import digital.kete.cadro.domain.Sound
import digital.kete.cadro.domain.SoundRole
import digital.kete.cadro.domain.Step
import digital.kete.cadro.domain.Take
import digital.kete.cadro.domain.TakeKind
import digital.kete.cadro.domain.Template
import digital.kete.cadro.domain.Transition
import digital.kete.cadro.domain.Words
import digital.kete.cadro.domain.apply
import java.io.File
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

    /** The database of the first version, as phones have it today. */
    @Test fun whatWasThereBeforeIdeasIsStillThere() = runBlocking {
        val name = "old.db"
        context.deleteDatabase(name)
        val project = Project(id = "old", title = "Before", createdAt = 3, sections = listOf(Section(name = "One")))
        context.openOrCreateDatabase(name, 0, null).run {
            execSQL("CREATE TABLE `projects` (`id` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL, `document` TEXT NOT NULL, `previous` TEXT, PRIMARY KEY(`id`))")
            execSQL("CREATE TABLE `templates` (`id` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `document` TEXT NOT NULL, PRIMARY KEY(`id`))")
            execSQL("INSERT INTO projects VALUES ('old', 3, ?, NULL)", arrayOf(kotlinx.serialization.json.Json.encodeToString(project)))
            version = 1
            close()
        }
        val opened = ProjectStore.open(context, media, name)
        try {
            assertEquals(project, opened.get("old")!!.copy(updatedAt = project.updatedAt))
            val idea = Idea(text = "Something", createdAt = 9)
            opened.save(idea); assertEquals(listOf(idea), opened.ideas.first())
            opened.save(idea.copy(text = "Else")); assertEquals("Else", opened.ideas.first().single().text)
            opened.deleteIdea(idea.id); assertTrue(opened.ideas.first().isEmpty())
            opened.save(Brand(id = "b", name = "Aqua")); assertEquals("Aqua", opened.brand("b")!!.name)
        } finally { opened.close(); context.deleteDatabase(name) }
    }

    @Test fun aBrandLeadsItsVideosAndLeavesThemWhole() = runBlocking {
        val brand = Brand(id = "b", name = "Aqua", dress = Dress(tint = 0x1C4ED8))
        store.save(brand)
        val id = store.add(Project(title = "A", createdAt = 0).apply(Edit.SetBrand(brand))).id
        val other = store.add(Project(title = "B", createdAt = 0)).id
        val logo = media.create("png").apply { writeText("logo"); setLastModified(0) }
        store.save(brand.copy(dress = brand.dress.copy(logo = logo.path)))
        assertEquals(logo.path, store.get(id)!!.dress.logo); assertNull(store.get(other)!!.dress.logo)
        val lost = media.create("mp4").apply { writeText("lost"); setLastModified(0) }
        store.clean(0)
        assertTrue("the logo stays, what nobody uses goes", logo.exists() && !lost.exists())
        store.deleteBrand("b"); store.clean(0)
        assertTrue("still used by the video", logo.exists())
        assertNull(store.brand("b")); assertNull(store.get(id)!!.brandId); assertEquals(0x1C4ED8, store.get(id)!!.dress.tint)
        store.delete(id); store.clean(0); assertTrue(!logo.exists())
    }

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

    @Test fun aTemplateKeepsItsMusicAndDressesWhatItStarts() = runBlocking {
        val music = media.create("mp3").apply { writeText("music") }
        val brand = Brand(name = "Aqua", dress = Dress(tint = 0x1C4ED8))
        store.save(brand)
        val template = Template("t", Words.same("Product"), listOf(Step(Words.same("Show"), seconds = 4)), mine = true, look = Dressing(Transition.FADE, Format.HORIZONTAL, null, brand.id, Sound(role = SoundRole.MUSIC, file = music.path, lengthMs = 9_000)))
        store.save(template)
        store.clean(minAgeMs = 0)
        assertTrue("a template needs its music", music.exists())
        val made = store.start(template, false, "en")
        assertEquals(brand.id, made.brandId); assertEquals(0x1C4ED8, made.dress.tint); assertEquals(Format.HORIZONTAL, made.format); assertEquals(1, made.sounds.size)
        store.deleteBrand(brand.id); music.delete()
        val bare = store.start(template, false, "en")
        assertEquals(null, bare.brandId); assertTrue(bare.sounds.isEmpty()); assertEquals(Transition.FADE, bare.transition)
    }
}
