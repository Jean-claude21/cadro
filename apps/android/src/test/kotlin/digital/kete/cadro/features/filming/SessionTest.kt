package digital.kete.cadro.features.filming

import digital.kete.cadro.domain.Edit
import digital.kete.cadro.domain.Project
import digital.kete.cadro.domain.SECOND
import digital.kete.cadro.domain.Section
import digital.kete.cadro.domain.Template
import digital.kete.cadro.domain.Timeline
import digital.kete.cadro.domain.apply
import digital.kete.cadro.domain.filming.Footage
import digital.kete.cadro.domain.filming.Projects
import digital.kete.cadro.domain.filming.Shooter
import digital.kete.cadro.domain.filming.Shooting
import digital.kete.cadro.domain.voice.Command
import digital.kete.cadro.domain.voice.Order
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SessionTest {
    private class Memory(var project: Project) : Projects {
        override suspend fun get(id: String) = project.takeIf { it.id == id }
        override suspend fun edit(id: String, vararg edits: Edit): Project { project = edits.fold(project) { p, e -> p.apply(e) }; return project }
    }

    /** A camera that follows the test clock and takes a little time to end a file. */
    private class FakeCamera(private val test: TestScope) : Shooter {
        var files = 0
        var dropped = 0
        var running = 0
        var broken = false
        /** How late the file is on the clock. */
        var late = 0L
        override suspend fun start(): Shooting {
            if (broken) error("camera taken by another app")
            check(running == 0) { "two recordings at once" }
            running++
            val number = ++files
            val began = test.currentTime
            return object : Shooting {
                override fun positionMs() = test.currentTime - began
                override suspend fun stop(): Footage { val length = positionMs() - late; delay(300); running--; return Footage("take$number.mp4", length, true) }
                override suspend fun drop() { running--; dropped++ }
            }
        }
    }

    private class FakePhone(var free: Long = Long.MAX_VALUE) : Phone {
        var marked: String? = null
        var signals = 0
        override fun freeBytes() = free
        override fun signal(): Long { signals++; return 400 }
        override suspend fun mark(section: String?) { marked = section }
    }

    private inner class Set(val test: TestScope, project: Project) {
        val memory = Memory(project)
        val camera = FakeCamera(test)
        val phone = FakePhone()
        val session = Session(project.id, memory, camera, phone, test.backgroundScope, 3, 5) { "Section $it" }
        val stage get() = session.state.value.stage
        fun pass(ms: Long) { test.advanceTimeBy(ms); test.runCurrent() }
        fun section(i: Int) = memory.project.sections[i]
    }

    private val plan = Project(id = "p", title = "T", createdAt = 0, sections = listOf(Section(id = "a", name = "A"), Section(id = "b", name = "B", filmLast = true), Section(id = "c", name = "C")))
    private val blank = Project(id = "p", title = "T", createdAt = 0)

    @Test fun oneSentenceCreatesTheSectionFilmsAndFilesIt() = runTest {
        val s = Set(this, blank)
        s.session.open()
        assertTrue(s.session.obey(Command(Order.FILM, 8)))
        s.pass(10)
        assertEquals(Stage.Counting(3), s.stage)
        assertEquals("Section 1", s.session.state.value.section!!.name)
        s.pass(3_100)
        assertTrue(s.stage is Stage.Recording)
        assertEquals("p/${s.section(0).id}", s.phone.marked)
        s.pass(8_000)
        assertEquals(Stage.Kept(true), s.stage)
        assertEquals(1, s.phone.signals)
        s.pass(Session.RESERVE + 1_000)
        assertEquals(Stage.Kept(false), s.stage)
        val take = s.section(0).take!!
        assertEquals(8_000L, take.keptMs)
        assertEquals("the two seconds before the action are in the file", 2_000.0, take.startMs.toDouble(), 100.0)
        assertTrue(take.lengthMs >= take.startMs + take.keptMs + 5_000)
        assertEquals(0L, s.section(0).overMs)
        assertNull(s.phone.marked)
        // Without a plan, another section follows.
        s.session.next()
        s.pass(500)
        assertEquals(Stage.Ready, s.stage)
        assertNull(s.session.state.value.sectionId)
    }

    @Test fun continueLosesNothingAndSilencesTheWord() = runTest {
        val s = Set(this, plan)
        s.session.open()
        s.session.film()
        s.pass(3_000 + 5_100 + 2_000)
        assertEquals(Stage.Kept(true), s.stage)
        assertTrue(s.session.obey(Command(Order.CONTINUE)))
        s.pass(50)
        assertTrue(s.stage is Stage.Over)
        s.pass(3_000)
        assertFalse("words belong to the video", s.session.obey(Command(Order.NEXT)))
        assertTrue(s.session.obey(Command(Order.STOP)))
        s.pass(1_000)
        val section = s.section(0)
        assertEquals(1, s.camera.files)
        assertEquals(5_100.0, section.overMs.toDouble(), 200.0)
        assertEquals(2, section.take!!.silences.size)
        val line = Timeline.of(s.memory.project)
        assertEquals(1f, line.filmedGain(3_000))
        assertEquals("the word is not heard", 0f, line.filmedGain(6_500))
        assertEquals(1f, line.filmedGain(9_000))
    }

    @Test fun theOldTakeStaysWhenFilmingAgain() = runTest {
        val s = Set(this, plan)
        s.session.open()
        s.session.film()
        s.pass(9_000)
        assertTrue(s.session.obey(Command(Order.AGAIN)))
        s.pass(3_300 + 5_200)
        s.session.next()
        s.pass(1_000)
        assertEquals(listOf("take1.mp4", "take2.mp4"), s.section(0).takes.map { it.file })
        assertEquals("take2.mp4", s.section(0).take!!.file)
        // B is filmed last: C comes first.
        assertEquals("c", s.session.state.value.sectionId)
    }

    @Test fun nextGoesThroughThePlanThenEnds() = runTest {
        val s = Set(this, plan)
        s.session.open()
        listOf("a", "c", "b").forEach { expected ->
            assertEquals(expected, s.session.state.value.sectionId)
            s.session.film()
            s.pass(9_000)
            s.session.next()
            s.pass(1_000)
        }
        assertEquals(Stage.Finished, s.stage)
        assertTrue(s.memory.project.isComplete)
    }

    @Test fun aCallDropsOnlyTheUnfinishedTake() = runTest {
        val s = Set(this, plan)
        s.session.open()
        s.session.film()
        s.pass(5_000)
        s.session.interrupt()
        s.pass(1_000)
        assertEquals(Stage.Interrupted, s.stage)
        assertEquals(1, s.camera.dropped)
        assertNull(s.section(0).take)
        // Once the planned time is reached, the take is safe.
        s.session.film()
        s.pass(9_000)
        s.session.interrupt()
        s.pass(1_000)
        assertEquals(Stage.Kept(false), s.stage)
        assertEquals(5_000L, s.section(0).take!!.keptMs)
        assertEquals(0, s.camera.running)
    }

    @Test fun stoppingEarlyKeepsWhatWasFilmed() = runTest {
        val s = Set(this, plan)
        s.session.open()
        s.session.film()
        s.pass(3_000 + 2_500)
        s.session.stop()
        s.pass(1_000)
        assertEquals(2_500.0, s.section(0).take!!.keptMs.toDouble(), 150.0)
    }

    @Test fun movingOnAtOnceKeepsTheWholeTime() = runTest {
        val s = Set(this, plan)
        s.camera.late = 200
        s.session.open()
        s.session.film()
        while (s.stage !is Stage.Kept) s.pass(10)
        s.session.next()
        s.pass(1_000)
        assertEquals(5_000L, s.section(0).take!!.keptMs)
        assertEquals("c", s.session.state.value.sectionId)
    }

    @Test fun cancellingTheCountdownLeavesNothing() = runTest {
        val s = Set(this, plan)
        s.session.open()
        s.session.film(12)
        s.pass(2_500)
        s.session.cancel()
        s.pass(500)
        assertEquals(Stage.Ready, s.stage)
        assertEquals(0, s.camera.running)
        assertTrue(s.memory.project.filled.isEmpty())
    }

    @Test fun lackOfSpaceIsSaidBeforeFilming() = runTest {
        val s = Set(this, plan)
        s.phone.free = 10
        s.session.open()
        s.session.film()
        s.pass(5_000)
        assertEquals(Stage.Full, s.stage)
        assertEquals(0, s.camera.files)
    }

    @Test fun aCameraThatFailsIsSaid() = runTest {
        val s = Set(this, plan)
        s.camera.broken = true
        s.session.open()
        s.session.film()
        s.pass(5_000)
        assertEquals(Stage.Failed, s.stage)
    }

    @Test fun quickOrdersNeverMixTakes() = runTest {
        val s = Set(this, plan)
        s.session.open()
        s.session.film()
        s.pass(8_200)
        s.session.next(4)
        s.session.film()
        s.pass(20_000)
        assertEquals(0, s.camera.running)
        assertEquals(5_000L, s.section(0).take!!.keptMs)
        assertEquals("a template keeps its own times", 3 * SECOND, Template.shipped.first().start(false, "en", 0).sections[0].plannedMs)
    }
}
