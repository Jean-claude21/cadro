package digital.kete.cadro.domain

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EditTest {
    private val filmed = Take(id = "t1", kind = TakeKind.FILMED, file = "a.mp4", lengthMs = 9_000, startMs = 1_000, keptMs = 5_000)
    private val project = Project(id = "p", title = "Test", createdAt = 1, sections = listOf("a", "b", "c").map { Section(id = it, name = it) })

    private fun Project.names() = sections.joinToString("") { it.name }

    @Test fun sectionsAreAddedMovedDuplicatedAndRemoved() {
        assertEquals("axbc", project.apply(Edit.AddSection(Section(name = "x"), 1)).names())
        assertEquals("bca", project.apply(Edit.MoveSection("a", 9)).names())
        assertEquals("aabc", project.apply(Edit.AddTake("a", filmed)).apply(Edit.DuplicateSection("a", "a2")).names())
        assertNull(project.apply(Edit.AddTake("a", filmed)).apply(Edit.DuplicateSection("a", "a2")).section("a2")!!.take)
        assertEquals("ac", project.apply(Edit.RemoveSection("b")).names())
    }

    @Test fun editsOnUnknownSectionsChangeNothing() {
        listOf(Edit.MoveSection("z", 0), Edit.DuplicateSection("z"), Edit.SetLength("z", 1), Edit.AddTake("z", filmed), Edit.RemoveTake("z"))
            .forEach { assertEquals(project, project.apply(it)) }
    }

    @Test fun aNewTakeKeepsTheOldOne() {
        val twice = project.apply(Edit.AddTake("a", filmed)).apply(Edit.AddTake("a", filmed.copy(id = "t2", file = "b.mp4")))
        assertEquals(listOf("t1", "t2"), twice.section("a")!!.takes.map { it.id })
        assertEquals("t2", twice.section("a")!!.take!!.id)
        assertEquals("t1", twice.apply(Edit.ChooseTake("a", "t1")).section("a")!!.take!!.id)
        assertEquals("t1", twice.apply(Edit.RemoveTake("a")).section("a")!!.take!!.id)
        assertEquals(setOf("b.mp4"), twice.apply(Edit.DropOldTakes).files())
    }

    @Test fun lengthFollowsWhatFillsTheSection() {
        assertEquals(SECOND, project.apply(Edit.SetLength("a", 0)).section("a")!!.lengthMs)
        assertEquals(MAX_SECTION_MS, project.apply(Edit.SetLength("a", 999_000)).section("a")!!.lengthMs)
        // Filming cannot last longer than what was filmed: 9 s minus the first one.
        val filled = project.apply(Edit.AddTake("a", filmed)).apply(Edit.SetLength("a", 20_000)).section("a")!!
        assertEquals(8_000L, filled.lengthMs)
        assertEquals(5_000L, filled.plannedMs)
        assertEquals(3_000L, filled.overMs)
        val picture = Take(kind = TakeKind.PICTURE, file = "a.jpg", lengthMs = 0, keptMs = 2_000)
        val shown = project.apply(Edit.AddTake("a", picture)).apply(Edit.SetLength("a", 20_000)).section("a")!!
        assertEquals(20_000L, shown.lengthMs)
        assertEquals(0L, shown.overMs)
    }

    @Test fun trimmingStaysInsideTheFile() {
        val cut = project.apply(Edit.AddTake("a", filmed)).apply(Edit.Trim("a", 8_000, 4_000)).section("a")!!.take!!
        assertEquals(5_000L to 4_000L, cut.startMs to cut.keptMs)
        assertEquals(9_000L, cut.lengthMs)
    }

    @Test fun oneStyleForAllRemovesExceptions() {
        val one = project.apply(Edit.StyleTexts(TextStyle.LARGE, "b"))
        assertEquals(TextStyle.LARGE, one.section("b")!!.textStyle)
        val all = one.apply(Edit.StyleTexts(TextStyle.CLEAN))
        assertTrue(all.sections.all { it.textStyle == null } && all.textStyle == TextStyle.CLEAN)
    }

    @Test fun thereIsOneNarrationAndOneMusic() {
        val a = Sound(role = SoundRole.VOICE, file = "v1", lengthMs = 10)
        val b = project.apply(Edit.PutSound(a)).apply(Edit.PutSound(Sound(role = SoundRole.MUSIC, file = "m", lengthMs = 10, volume = 180)))
        val c = b.apply(Edit.PutSound(a.copy(file = "v2")))
        assertEquals(setOf("v2", "m"), c.files())
        assertEquals(100, c.sound(SoundRole.MUSIC)!!.volume)
        assertEquals(setOf("m"), c.apply(Edit.RemoveSound(SoundRole.VOICE)).files())
    }

    @Test fun nextSkipsWhatIsFilmedLast() {
        val last = project.apply(Edit.SetFilmLast("a", true))
        assertEquals("b", last.nextToFill()!!.id)
        assertEquals("c", last.nextToFill("b")!!.id)
        assertEquals("a", last.apply(Edit.AddTake("b", filmed)).apply(Edit.AddTake("c", filmed)).nextToFill()!!.id)
        assertFalse(last.isComplete)
    }

    @Test fun documentsFromOtherVersionsAreRead() {
        val json = Json { ignoreUnknownKeys = true }
        val old = """{"title":"Old","createdAt":3,"future":true,"sections":[{"name":"One","newSetting":5}]}"""
        val read = json.decodeFromString<Project>(old)
        assertEquals(5_000L, read.sections.single().plannedMs)
        assertEquals(read, json.decodeFromString<Project>(json.encodeToString(read)))
    }
}
