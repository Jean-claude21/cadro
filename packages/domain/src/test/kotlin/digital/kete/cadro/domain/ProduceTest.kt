package digital.kete.cadro.domain

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ProduceTest {
    private fun take(file: String, kind: TakeKind = TakeKind.FILMED, length: Long = 9_000) = Take(id = "t$file", kind = kind, file = file, lengthMs = if (kind == TakeKind.PICTURE) 0 else length, keptMs = 4_000)
    private fun section(name: String, part: Part = Part.CORE, place: String = "", full: Boolean = true) =
        Section(id = name, name = name, part = part, place = place).let { if (full) it.copy(takes = listOf(take(name)), takeId = "t$name") else it }
    private fun project(id: String, vararg sections: Section) = Project(id = id, title = id, createdAt = 0, sections = sections.toList())
    private fun Project.line() = sections.joinToString("") { it.name }

    @Test fun everyStartMeetsEveryEnd() {
        val p = project("p", section("1", Part.START), section("2", Part.START), section("3", Part.START), section("a"), section("b"), section("x", Part.END), section("y", Part.END))
        assertEquals(listOf("1abx", "1aby", "2abx", "2aby", "3abx", "3aby"), p.versions().map { it.project.line() })
        assertEquals(listOf("1abx", "3abx"), p.versions(setOf("2", "y")).map { it.project.line() })
        assertTrue(p.versions(setOf("x", "y")).isEmpty())
        assertEquals("2aby", p.version("2/y").line())
        assertEquals(6, p.versions().map { it.id }.toSet().size)
        assertEquals(16_000L, Timeline.of(p.version()).lengthMs)
    }

    @Test fun withoutStartsAndEndsNothingChanges() {
        val p = project("p", section("a"), section("b", full = false))
        assertFalse(p.varies)
        assertSame(p, p.version())
        assertEquals(listOf("ab"), p.versions().map { it.project.line() })
    }

    @Test fun aStartNotFilmedYetMakesNoVersion() {
        val p = project("p", section("1", Part.START), section("2", Part.START, full = false), section("a"))
        assertEquals(listOf("1a"), p.versions().map { it.project.line() })
    }

    @Test fun startsStayFirstAndEndsLast() {
        val p = project("p", section("a"), section("b"), section("c")).apply(Edit.SetPart("c", Part.START)).apply(Edit.SetPart("a", Part.END))
        assertEquals("cba", p.line())
        assertEquals("a start cannot go after the core", "cba", p.apply(Edit.MoveSection("c", 2)).line())
        assertEquals("cbza", p.apply(Edit.AddSection(section("z"))).line())
    }

    @Test fun oldVideosAreReadAsTheyWere() {
        val old = """{"id":"p","title":"T","createdAt":1,"sections":[{"id":"a","name":"A"}]}"""
        assertEquals(Part.CORE, Json.decodeFromString<Project>(old).sections[0].part)
    }

    @Test fun aSessionGroupsWhatSharesAPlace() {
        val one = project("1", section("a", place = "Table", full = false), section("b", place = "window", full = false), section("c", full = false))
        val two = project("2", section("d", place = " table ", full = false), section("e", place = "Window", full = false), section("f", place = "Table"))
        val byVideo = batch(listOf(one, two), BatchOrder.VIDEO)
        val byPlace = batch(listOf(one, two), BatchOrder.PLACE)
        assertEquals("abcde", byVideo.joinToString("") { it.section.name })
        assertEquals("adbec", byPlace.joinToString("") { it.section.name })
        assertEquals("each goes back to its video", listOf("1", "2", "1", "2", "1"), byPlace.map { it.project.id })
        assertEquals(5, setups(byVideo)); assertEquals(3, setups(byPlace)); assertEquals(0, setups(emptyList()))
    }

    @Test fun manyFilesFillThenAdd() {
        val p = project("p", section("a", full = false), section("b"), section("c", full = false))
        val files = listOf(take("x"), take("y", TakeKind.PICTURE), take("z"))
        val after = p.spread(files) { "N$it" }.fold(p) { now, edit -> now.apply(edit) }
        assertEquals("abcN4", after.line())
        assertEquals(listOf("tx", "tb", "ty", "tz"), after.sections.map { it.takeId })
        assertEquals("a picture lasts the planned time", 5_000L, after.section("c")!!.lengthMs)
        assertEquals("abcN4N5N6", p.spread(files, fill = false) { "N$it" }.fold(p) { now, edit -> now.apply(edit) }.line())
        assertEquals("fewer files than places", "abc", p.spread(files.take(1)) { "N$it" }.fold(p) { now, edit -> now.apply(edit) }.line())
    }

    @Test fun aShotServesTwice() {
        val one = project("1", section("a"), section("b", full = false))
        val found = library(listOf(one, one.copy(id = "2")), except = null)
        assertEquals("a copy of a video is not a second shot", 1, found.size)
        assertTrue(library(listOf(one), except = "1").isEmpty())
        val again = found[0].take.reused()
        assertNotEquals(found[0].take.id, again.id); assertEquals(found[0].take.file, again.file)
    }
}
