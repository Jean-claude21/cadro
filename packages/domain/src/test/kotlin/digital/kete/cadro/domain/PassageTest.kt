package digital.kete.cadro.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PassageTest {
    private fun section(id: String, ms: Long = 4_000) = Take(id = "t$id", kind = TakeKind.FILMED, file = "/$id.mp4", lengthMs = 10_000, startMs = 1_000, keptMs = ms).let { Section(id = id, name = id, takes = listOf(it), takeId = it.id) }
    private val project = Project(title = "p", createdAt = 0, sections = listOf(section("a"), section("b"), section("c", 600)))
    private fun Project.kinds() = Timeline.of(this).shots.map { it.arrives.kind to it.leaves.kind }

    @Test fun onePassageCanDiffer() {
        val whole = project.apply(Edit.SetPassage(Passage(Transition.SLIDE)))
        assertEquals(listOf(Transition.CUT to Transition.SLIDE, Transition.SLIDE to Transition.SLIDE, Transition.SLIDE to Transition.CUT), whole.kinds())
        val one = whole.apply(Edit.SetPassage(Passage(Transition.BURN, Pace(800)), "c"))
        assertEquals(listOf(Transition.CUT to Transition.SLIDE, Transition.SLIDE to Transition.BURN, Transition.BURN to Transition.CUT), one.kinds())
        assertNull("the same as everywhere is not its own", whole.apply(Edit.SetPassage(Passage(Transition.SLIDE), "c")).section("c")!!.arrival)
        assertTrue(one.apply(Edit.SetPassage(Passage(Transition.IRIS))).sections.all { it.arrival == null })
        Transition.entries.forEach { assertEquals(it.name, Timeline.of(project).lengthMs, Timeline.of(project.apply(Edit.SetPassage(Passage(it, Pace(1_500))))).lengthMs) }
    }

    @Test fun aShortSectionKeepsHalfOfItsTimeClear() {
        val shots = Timeline.of(project.apply(Edit.SetPassage(Passage(Transition.CROSSFADE, Pace(1_500))))).shots
        assertNull("nothing before the first one", shots[0].mix(0))
        assertEquals(0f, shots[1].mix(0)!!, .001f); assertEquals(.5f, shots[1].mix(750)!!, .01f); assertNull(shots[1].mix(1_500))
        assertTrue(shots[2].mix(299)!! > .9f); assertNull(shots[2].mix(300))
        assertEquals("the light does not change", Motion(), shots[1].motion(0))
    }

    @Test fun strengthAndLengthAreFollowed() {
        fun zoom(pace: Pace) = Timeline.of(project.apply(Edit.SetPassage(Passage(Transition.ZOOM, pace)))).shots[1]
        assertEquals(1.35f, zoom(Pace()).motion(0).zoom, .001f); assertEquals(1.525f, zoom(Pace(strength = 150)).motion(0).zoom, .001f)
        assertEquals(1f, zoom(Pace(200)).motion(100).zoom, .001f); assertTrue(zoom(Pace(1_500)).motion(100).zoom > 1.2f)
    }

    @Test fun aLookAroundOnePassage() {
        val near = project.around("b")!!
        assertEquals(2_400, Timeline.of(near).lengthMs)
        assertEquals(listOf(3_800L, 1_000L), near.sections.map { it.take!!.startMs })
        assertNull(project.around("a"))
    }

    @Test fun aTemplateKeepsEachPassage() {
        val mine = Template.from(project.apply(Edit.SetPassage(Passage(Transition.LEAK, Pace(700)))).apply(Edit.SetPassage(Passage(Transition.GLITCH), "b")), "Mine", true, true)
        val again = TemplateFile.read(TemplateFile.write(mine))!!.start(false, "en", 0)
        assertEquals(Passage(Transition.LEAK, Pace(700)), again.passageTo(again.sections[2])); assertEquals(Transition.GLITCH, again.sections[1].arrival!!.kind)
        // A transition this version does not know becomes a plain cut.
        assertEquals(Transition.CUT, TemplateFile.read(TemplateFile.write(mine).replace("GLITCH", "LATER"))!!.steps[1].arrival!!.kind)
    }
}
