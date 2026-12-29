package digital.kete.cadro.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

class CutTest {
    private fun section(id: String, start: Long = 2_000, kept: Long = 4_000, length: Long = 10_000) = Take(id = "t$id", kind = TakeKind.FILMED, file = "/$id.mp4", lengthMs = length, startMs = start, keptMs = kept).let { Section(id = id, name = id, plannedMs = kept, takes = listOf(it), takeId = it.id) }
    private val project = Project(title = "p", createdAt = 0, transition = Transition.FADE, sections = listOf(section("a"), section("b"), section("c")))
    private fun Project.shots() = Timeline.of(this).shots

    @Test fun speedChangesTheTimeOnScreenAndNothingInTheFile() {
        val said = project.apply(Edit.PutCaptions("b", "tb", listOf(Caption(3_000, 5_000, "Hello"))))
        val slow = said.apply(Edit.SetSpeed("b", 50))
        assertEquals(8_000, slow.section("b")!!.lengthMs); assertEquals(16_000, Timeline.of(slow).lengthMs)
        assertEquals(12_000, slow.shots()[2].atMs)
        assertEquals(Caption(2_000, 6_000, "Hello"), slow.shots()[1].captions.single())
        assertEquals(4_000, slow.section("b")!!.take!!.keptMs)
        assertEquals(1_000, said.apply(Edit.SetSpeed("b", 400)).section("b")!!.lengthMs)
        // Asking for six seconds of slow video reads three seconds of the file.
        assertEquals(3_000, slow.apply(Edit.SetLength("b", 6_000)).section("b")!!.take!!.keptMs)
        assertEquals("never more than was filmed", 16_000, slow.section("b")!!.maxMs)
        assertEquals(16_000, slow.apply(Edit.SetLength("b", 60_000)).section("b")!!.lengthMs)
    }

    @Test fun twoHalvesPlayWhatWasThere() {
        val cut = project.apply(Edit.SetSpeed("b", 200)).let { it to it.apply(Edit.Split("b", 3_500, "b 2", "b2")) }
        assertEquals(listOf("a", "b", "b2", "c"), cut.second.sections.map { it.id })
        fun read(p: Project) = p.shots().filter { it.section.id.startsWith("b") }
        assertEquals(listOf(2_000L to 1_500L, 3_500L to 2_500L), read(cut.second).map { it.take.startMs to it.take.keptMs })
        assertEquals(Timeline.of(cut.first).lengthMs, Timeline.of(cut.second).lengthMs)
        assertEquals("nothing shows between them", listOf(Transition.FADE, Transition.CUT, Transition.FADE), cut.second.shots().drop(1).map { it.arrives.kind })
        assertEquals("too close to the end", project, project.apply(Edit.Split("b", 5_800, "x")))
        assertEquals(4, cut.second.sections.flatMap { it.takes }.map { it.id }.distinct().size)
    }

    @Test fun aPictureStandsStillThenTheVideoGoesOn() {
        val held = project.apply(Edit.SetHold("b", Hold("/still.jpg", 3_000, 1_500)))
        val shots = held.shots().filter { it.section.id == "b" }
        assertEquals(listOf(TakeKind.FILMED, TakeKind.PICTURE, TakeKind.FILMED), shots.map { it.take.kind })
        assertEquals(listOf(4_000L, 5_000L, 6_500L), shots.map { it.atMs })
        assertEquals(5_500, held.section("b")!!.lengthMs); assertEquals(13_500, Timeline.of(held).lengthMs)
        assertTrue("/still.jpg" in held.files())
        assertEquals("left out of what plays, it takes no time", 1_000, held.apply(Edit.Trim("b", 5_000, 1_000)).section("b")!!.lengthMs)
        val halves = held.apply(Edit.Split("b", 4_000, "b 2", "b2"))
        assertNotNull(halves.section("b")!!.take!!.hold); assertNull(halves.section("b2")!!.take!!.hold)
        assertEquals(13_500, Timeline.of(halves).lengthMs)
    }

    @Test fun soundIsHeardUnderTheNeighbours() {
        val heard = project.apply(Edit.Spill("b", 1_000, 1_500))
        val line = Timeline.of(heard)
        assertEquals(12_000, line.lengthMs)
        assertEquals(listOf(Triple(3_000L, 1_000L, 1_000L), Triple(8_000L, 6_000L, 1_500L)), line.layers.map { Triple(it.atMs, it.sound.fromMs, it.lengthMs) })
        // No more than the file holds, and nothing for a muted section.
        assertEquals(500, Timeline.of(Project(title = "x", createdAt = 0, sections = listOf(section("a"), section("b", start = 500))).apply(Edit.Spill("b", 3_000, 0))).layers.single().lengthMs)
        assertTrue(Timeline.of(heard.apply(Edit.Mute("b", true))).layers.isEmpty())
        assertTrue("nothing before the first section", Timeline.of(project.apply(Edit.Spill("a", 1_000, 0))).layers.isEmpty())
    }

    private fun pulse(everyMs: Double, firstMs: Double, seconds: Int = 40, noise: Float = .05f): List<Float> = Random(3).let { chance ->
        List(seconds * 100) { i -> val since = (i * 10.0 - firstMs).mod(everyMs); (if (since < 120) .7f * (1 - since.toFloat() / 140) else .06f) + chance.nextFloat() * noise }
    }

    @Test fun aRegularPulseIsFound() {
        listOf(500.0 to 130.0, 612.0 to 40.0, 400.0 to 250.0, 857.0 to 600.0).forEach { (every, first) ->
            val beats = beats(pulse(every, first), 10)
            assertNotNull("$every", beats)
            assertTrue("$every: ${beats!!.everyMs}", abs(beats.everyMs - every) < 3)
            (1..30).forEach { n -> (first + n * every).toLong().let { real -> assertTrue("$every beat $n: ${beats.near(real)} for $real", abs(beats.near(real) - real) <= 45) } }
        }
    }

    @Test fun whatHasNoPulseSaysNothing() {
        val chance = Random(5)
        assertNull("noise", beats(List(4_000) { .3f + chance.nextFloat() * .2f }, 10))
        assertNull("steady", beats(List(4_000) { .4f }, 10))
        assertNull("too short", beats(pulse(500.0, 0.0, seconds = 4), 10))
        var next = 0; var since = 99
        assertNull("speech", beats(List(4_000) { if (it >= next) { since = 0; next = it + 15 + chance.nextInt(90) } else since++; if (since < 20) .5f - since * .02f else .03f + chance.nextFloat() * .02f }, 10))
    }

    @Test fun cutsGoToTheNearestBeat() {
        val music = Sound(role = SoundRole.MUSIC, file = "/m", lengthMs = 60_000, fromMs = 100)
        val beats = Beats(700.0, 100.0)
        val plan = project.onBeat(music, beats)!!
        val after = plan.edits.fold(project) { p, e -> p.apply(e) }
        var end = 0L
        after.sections.forEach { end += it.lengthMs; assertTrue("$end", abs(end % 700.0).let { minOf(it, 700 - it) } <= 2) }
        assertEquals(plan.lengthMs, Timeline.of(after).lengthMs); assertTrue(plan.mostMs <= 350)
        assertNull("already on the beat", after.onBeat(music, beats))
        // A take with nothing left is cut shorter, never longer.
        val full = Project(title = "f", createdAt = 0, sections = listOf(section("a", 0, 4_000, 4_000), section("b")))
        assertTrue(full.onBeat(music, beats)!!.edits.fold(full) { p, e -> p.apply(e) }.sections[0].lengthMs <= 4_000)
    }
}
