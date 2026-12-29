package digital.kete.cadro.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeliveryTest {
    private fun section(id: String, ms: Long = 5_000, said: String? = null, text: String = "", sound: Boolean = true) =
        Take(id = "t$id", kind = TakeKind.FILMED, file = "f$id", lengthMs = 20_000, keptMs = ms, hasSound = sound, captions = said?.let { listOf(Caption(0, 2_000, it)) }).let { Section(id = id, name = id, takes = listOf(it), takeId = it.id, text = text) }
    private fun project(brief: Brief?, vararg sections: Section) = Project(id = "p", title = "Bottle: one", createdAt = 0, brief = brief, sections = sections.toList())

    @Test fun nothingAskedNothingControlled() = assertTrue(project(null, section("a")).controls().isEmpty())

    @Test fun theLengthIsCompared() {
        val brief = Brief("", minSeconds = 20, maxSeconds = 30)
        assertEquals(Verdict.WRONG, project(brief, section("a", 10_000)).controls().single().verdict)
        assertEquals(Verdict.GOOD, project(brief, section("a", 15_000), section("b", 15_300)).controls().single().verdict)
        assertEquals(Verdict.WRONG, project(brief, section("a", 18_000), section("b", 18_000)).controls().single().verdict)
    }

    @Test fun aSentenceIsFoundWrittenOrSpokenEvenMisheard() {
        val brief = Brief("", say = listOf("Elle garde le froid toute la journée"))
        fun verdict(vararg s: Section) = project(brief, *s).controls().single().verdict
        assertEquals(Verdict.GOOD, verdict(section("a", text = "Elle garde le froid, toute la journée !", said = "")))
        assertEquals(Verdict.GOOD, verdict(section("a", said = "Et puis elle garde le froid toutes la journee")))
        assertEquals("said over two takes", Verdict.GOOD, verdict(section("a", said = "elle garde le froid"), section("b", said = "toute la journée")))
        assertEquals("nobody listened", Verdict.UNSURE, verdict(section("a")))
        assertEquals(Verdict.WRONG, verdict(section("a", said = "Elle est belle toute la journée")))
        assertEquals("nothing to hear", Verdict.WRONG, verdict(section("a", sound = false)))
    }

    @Test fun wordsFarApartAreNotTheSentence() = assertFalse(holds("elle a dit que tout le monde garde son sang malgré le froid et marche toute une journée la nuit", "Elle garde le froid toute la journée"))

    @Test fun correctionsAreNotedAndTicked() {
        val noted = project(null, section("a")).apply(Edit.AddAsks(listOf(" Shorter start ", "", "Louder")))
        assertEquals(listOf("Shorter start", "Louder"), noted.asks.map { it.text })
        assertEquals(Control.Asks(Verdict.WRONG, 1), noted.apply(Edit.CheckAsk(noted.asks[0].id, true)).controls().single())
        assertEquals(1, noted.apply(Edit.RemoveAsk(noted.asks[0].id)).asks.size)
    }

    @Test fun everyDeliveryKeepsItsNumber() {
        val one = project(null, section("a")).apply(Edit.Exported(Export("1", 1, 5, true), listOf(Export("1b", 1, 5, true))))
        assertEquals(1, one.export!!.delivery); assertEquals("Aqua - Bottle one - V2", one.fileName("Aqua").replace("  ", " "))
        val two = one.apply(Edit.Exported(Export("2", 2, 5, true), emptyList()))
        assertEquals(listOf("2" to 2, "1" to 1, "1b" to 1), two.history.map { it.uri to it.delivery })
    }

    @Test fun aBrandDressesAVideoAndLeavesItAsItIs() {
        val brand = Brand(id = "b", name = "Aqua", dress = Dress("logo", tint = 0x0055AA), textStyle = TextStyle.LARGE, format = Format.HORIZONTAL)
        val dressed = project(null, section("a")).apply(Edit.SetBrand(brand))
        assertEquals(brand.dress, dressed.dress); assertEquals(TextStyle.LARGE, dressed.textStyle); assertEquals("already filmed standing", Format.VERTICAL, dressed.format)
        assertEquals(Format.HORIZONTAL, project(null).apply(Edit.SetBrand(brand)).format)
        assertTrue("logo" in dressed.files())
        val out = dressed.apply(Edit.SetBrand(null)); assertNull(out.brandId); assertEquals(brand.dress, out.dress)
    }

    @Test fun transitionsAreBetweenSectionsOnly() {
        val p = project(null, section("a", 6_000), section("b"), section("c")).copy(transition = Transition.FADE).apply(Edit.CutSilences("a", listOf(Span(2_000, 3_000))))
        val shots = Timeline.of(p).shots
        assertEquals(listOf(Transition.CUT, Transition.CUT, Transition.FADE, Transition.FADE), shots.map { it.arrives.kind })
        assertEquals(listOf(Transition.CUT, Transition.FADE, Transition.FADE, Transition.CUT), shots.map { it.leaves.kind })
        assertEquals(Timeline.of(p.copy(transition = Transition.CUT)).lengthMs, Timeline.of(p).lengthMs)
    }

    @Test fun aNewPlaceBehindKeepsTheOriginal() {
        val p = project(null, section("a")).apply(Edit.SetScene("a", "ta", Scene("new", Backdrop.BLUR)))
        assertEquals("new", p.section("a")!!.take!!.shownFile); assertTrue(p.files().containsAll(setOf("fa", "new")))
        assertEquals("fa", p.apply(Edit.SetScene("a", "ta", null)).section("a")!!.take!!.shownFile)
    }

    @Test fun inkIsReadableOnAnyColour() { assertEquals(0xFFFFFF, inkOn(0x102040)); assertEquals(0x161617, inkOn(0xFFE000)); assertEquals(0xFFFFFF, inkOn(0xC02020)) }
}
