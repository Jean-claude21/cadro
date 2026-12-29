package digital.kete.cadro.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SheetTest {
    private val take = Take(id = "t", kind = TakeKind.FILMED, file = "/private/secret-name.mp4", lengthMs = 4_300, keptMs = 4_300, captions = listOf())
    private val project = Project(
        id = "p", title = "Film", createdAt = 1, dress = Dress(logo = "/private/logo.png"), brief = Brief("Say it", maxSeconds = 30),
        sounds = listOf(Sound(role = SoundRole.MUSIC, file = "/private/song.mp3", name = "My song", lengthMs = 9)),
        sections = listOf(Section(id = "a", name = "One", takes = listOf(take), takeId = "t"), Section(id = "b", name = "Two", script = "Hello")), asks = listOf(Ask(text = "Shorter")),
    )
    private fun change(vararg words: Received.Words, add: List<Received.Added> = emptyList(), title: String? = null) = Received(1, "p", "Helper", Received.CHANGE, title = title, sections = words.toList(), add = add)
    private fun Project.with(edits: List<Edit>) = edits.fold(this) { now, edit -> now.apply(edit) }

    @Test fun onlyWordsAndTimesLeave() {
        val sent = project.sheet("Aqua").write()
        listOf("private", "secret", "mp4", "song", "logo", "null").forEach { assertFalse("$it in $sent", it in sent) }
        listOf("One", "Hello", "Say it", "Shorter", "Aqua", "4.3").forEach { assertTrue("$it not in $sent", it in sent) }
    }

    @Test fun longWordsAreCutOnTheirWayOut() {
        val long = Project(id = "p", title = "T".repeat(900), createdAt = 1, sections = List(300) { Section(name = "N", tip = "x".repeat(9_000)) }).sheet(null)
        assertEquals(200, long.title.length); assertEquals(200, long.sections.size); assertEquals(2_000, long.sections[0].tip.length)
    }

    @Test fun wordsChangeAndWhatIsFilmedStays() {
        val after = project.with(project.answer(listOf(change(Received.Words("a", name = "First", seconds = 9.0, script = "Hi"), Received.Words("b", seconds = 7.0, text = "Look"), title = "New"))))
        assertEquals("New", after.title); assertEquals("First", after.sections[0].name); assertEquals("Hi", after.sections[0].script)
        assertEquals(take, after.sections[0].take); assertEquals(4_300, after.sections[0].lengthMs); assertEquals(5_000, after.sections[0].plannedMs)
        assertEquals(7_000, after.sections[1].plannedMs); assertEquals("Hello", after.sections[1].script); assertEquals("Look", after.sections[1].text)
        assertEquals(News("Helper"), after.news)
    }

    @Test fun aSectionThatIsGoneIsSaidAndNotPutBack() {
        val after = project.with(project.answer(listOf(change(Received.Words("gone", name = "X")))))
        assertEquals(2, after.sections.size); assertEquals(1, after.news!!.lost)
    }

    @Test fun newSectionsFindTheirPlaceAndArriveOnce() {
        val row = Sheet.Row("c", "Between", 3.0)
        val once = project.with(project.answer(listOf(change(add = listOf(Received.Added("a", row), Received.Added("c", Sheet.Row("d", "Then", 900.0)), Received.Added("lost", Sheet.Row("e", "Last", 2.0)))))))
        assertEquals(listOf("a", "c", "d", "b", "e"), once.sections.map { it.id }); assertEquals(MAX_SECTION_MS, once.sections[2].plannedMs)
        assertEquals(5, once.with(once.answer(listOf(change(add = listOf(Received.Added("a", row)))))).sections.size)
    }

    @Test fun aVideoArrivesReadyToFilm() {
        val got = Sheet.wire.decodeFromString<Received>("""{"id":7,"video":"v","author":"Helper","kind":"create","sheet":{"id":"v","title":"Launch","format":"HORIZONTAL","sections":[{"id":"1","name":"End","seconds":4,"part":"END"},{"id":"2","name":"Open","seconds":2.5,"tip":"Close","unknown":1}],"corrections":[]}}""")
        val made = got.video(5)!!
        assertEquals("v", made.id); assertEquals(Format.HORIZONTAL, made.format); assertEquals(listOf("Open", "End"), made.sections.map { it.name }); assertEquals(2_500, made.sections[0].plannedMs)
        assertTrue(made.news!!.made); assertTrue(made.filled.isEmpty())
        assertNull(got.copy(sheet = got.sheet!!.copy(sections = emptyList())).video(5))
    }

    @Test fun titleAndDescriptionArriveAndGo() {
        val after = project.with(project.answer(listOf(Received(2, "p", "Helper", Received.POST, post = Post("Cold all day", "Three colours")))))
        assertEquals("Cold all day", after.post!!.title); assertNull(after.apply(Edit.SetPost(Post(" ", ""))).post)
    }

    @Test fun nothingToDoSaysNothing() = assertEquals(emptyList<Edit>(), project.answer(listOf(Received(3, "p", "Helper", Received.IDEA, text = "x"))))

    @Test fun anAssistantDressesAVideo() {
        val brand = Brand(id = "n", name = "Nord")
        val look = Received(4, "p", "Helper", Received.LOOK, transition = Transition.CROSSFADE, format = Format.HORIZONTAL, brand = "nord", sections = listOf(Received.Words("b", transition = Transition.WHIP), Received.Words("gone", transition = Transition.FADE)))
        val after = project.with(project.answer(listOf(look), listOf(brand)))
        assertEquals(Transition.CROSSFADE, after.transition); assertEquals(Format.HORIZONTAL, after.format); assertEquals("n", after.brandId)
        assertEquals(Transition.WHIP, after.section("b")!!.arrival!!.kind); assertEquals(1, after.news!!.lost)
        assertEquals(Transition.WHIP, after.sheet("Nord").sections.first { it.id == "b" }.transition)
        assertEquals("an unknown brand changes nothing", project.brandId, project.with(project.answer(listOf(look))).brandId)
    }
}
