package digital.kete.cadro.features.filming

import digital.kete.cadro.domain.Edit
import digital.kete.cadro.domain.Project
import digital.kete.cadro.domain.Section
import digital.kete.cadro.domain.Take
import digital.kete.cadro.domain.apply
import digital.kete.cadro.domain.filming.Advice
import digital.kete.cadro.domain.filming.Face
import digital.kete.cadro.domain.filming.Footage
import digital.kete.cadro.domain.filming.Projects
import digital.kete.cadro.domain.filming.Shooter
import digital.kete.cadro.domain.filming.Shooting
import digital.kete.cadro.domain.filming.Sight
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DirectorTest {
    private val good = Sight(tilt = 0f, face = Face(.35f, .2f, .65f, .4f), lux = 200f)
    private val plan = Project(id = "p", title = "T", createdAt = 0, sections = listOf("A", "B", "C").map { Section(id = it, name = it, plannedMs = 4_000) })

    private inner class Room(val test: TestScope, var guide: Guide, project: Project = plan, sight: Sight = good) : Surroundings {
        var project = project
        var sight = sight
        var noise = Finding.GOOD
        var minutes = 60
        var able = true
        var away: Boolean? = false
        val said = mutableListOf<Line>()
        val finished = mutableListOf<Line>()
        /** True as soon as anything is said while a file is being written. */
        var spoiled = false
        private var recording = 0
        private val camera = object : Shooter {
            override suspend fun start(): Shooting {
                recording++
                val began = test.currentTime
                return object : Shooting {
                    override fun positionMs() = test.currentTime - began
                    override suspend fun stop(): Footage { recording--; return Footage("f$began.mp4", positionMs(), true) }
                    override suspend fun drop() { recording-- }
                }
            }
        }
        private val memory = object : Projects {
            override suspend fun get(id: String) = this@Room.project
            override suspend fun edit(id: String, vararg edits: Edit): Project { this@Room.project = edits.fold(this@Room.project) { p, e -> p.apply(e) }; return this@Room.project }
        }
        private val phone = object : Phone {
            override fun freeBytes() = Long.MAX_VALUE
            override fun signal() = 0L
            override suspend fun mark(section: String?) = Unit
        }
        val session = Session("p", memory, camera, phone, test.backgroundScope, 3, 5) { "Section $it" }
        val director = Director(session, this, { guide }, test.backgroundScope)
        override val now get() = test.currentTime
        override fun sight() = sight
        override fun sound() = noise
        override fun minutes() = minutes
        override suspend fun say(line: Line): Boolean {
            if (!able) return false
            said += line
            repeat(15) { if (recording > 0) spoiled = true; delay(100) }
            finished += line
            return true
        }
        override suspend fun away(take: Take): Boolean? { delay(500); return away }
        suspend fun open(blank: Boolean = false) { session.open(blank = blank); director.start(); pass(1) }
        fun pass(ms: Long) { test.advanceTimeBy(ms); test.runCurrent() }
        val stage get() = session.state.value.stage
        val state get() = director.state.value
    }

    @Test fun aGoodPlaceIsCheckedInLessThanFiveSecondsThenTheSectionIsAnnounced() = runTest {
        val r = Room(this, Guide(on = true))
        r.open()
        assertNotNull(r.state.check)
        assertTrue(r.said.isEmpty())
        r.pass(4_000)
        assertNull(r.state.check)
        assertEquals("A", (r.said.first() as Line.Announce).section.name)
        r.pass(5_000)
        assertEquals("announced once, praised once", listOf(Line.Announce::class, Line.Framed::class), r.said.map { it::class })
    }

    @Test fun aProblemIsSaidAndNeverPreventsFilming() = runTest {
        val r = Room(this, Guide(on = true)).apply { noise = Finding.NOISY }
        r.open()
        r.pass(10_000)
        assertEquals(Finding.NOISY, r.state.check!!.problem)
        assertTrue(r.said.isEmpty())
        r.session.film()
        r.pass(100)
        assertNull(r.state.check)
        assertTrue(r.stage is Stage.Counting)
    }

    @Test fun oneAdviceAtATimeTheWorstFirstThenItGoes() = runTest {
        val r = Room(this, Guide(on = true, check = false), sight = Sight(tilt = 12f, face = Face(.3f, -.05f, .7f, .3f), lux = 5f))
        r.open()
        r.pass(6_000)
        assertEquals(Advice.TILT, r.state.advice)
        r.sight = r.sight.copy(tilt = 0f)
        r.pass(3_000)
        assertEquals(Advice.HEAD, r.state.advice)
        r.sight = r.sight.copy(face = good.face)
        r.pass(3_000)
        assertEquals(Advice.DARK, r.state.advice)
        r.sight = good
        r.pass(4_000)
        assertNull(r.state.advice)
        assertEquals(listOf(Advice.TILT, Advice.HEAD, Advice.DARK), r.said.filterIsInstance<Line.Fix>().map { it.advice })
        assertEquals(Line.Framed, r.said.last())
    }

    @Test fun withoutCertaintyNothingIsSaid() = runTest {
        val r = Room(this, Guide(on = true, check = false), sight = Sight())
        r.open()
        r.pass(20_000)
        assertEquals(1, r.said.size)
        assertNull(r.state.advice)
    }

    @Test fun silentShowsTheSameAdvice() = runTest {
        val r = Room(this, Guide(on = false, check = false), sight = good.copy(tilt = -9f))
        r.open()
        r.pass(5_000)
        assertTrue(r.said.isEmpty())
        assertEquals(Advice.TILT, r.state.advice)
    }

    @Test fun neverAWordWhileTheCameraRuns() = runTest {
        val r = Room(this, Guide(on = true, check = false, chain = true, gaze = true), sight = good.copy(tilt = 9f)).apply { away = true }
        r.open()
        r.pass(300)
        assertTrue(r.state.speaking)
        assertFalse("its own voice is not an order", r.director.hears)
        r.session.film()
        repeat(900) { r.pass(100) }
        assertEquals(Stage.Finished, r.stage)
        assertFalse(r.spoiled)
        assertTrue(r.said.count { it == Line.Gaze } >= 2)
    }

    @Test fun theChainFilmsThePlanWithoutBeingTouched() = runTest {
        val r = Room(this, Guide(on = true, check = false, chain = true))
        r.open()
        r.pass(8_000)
        assertEquals("the first take waits for the person", Stage.Ready, r.stage)
        r.session.film()
        r.pass(3_000 + 4_200 + 2_500 + 300)
        assertEquals("B", r.session.state.value.sectionId)
        assertNotNull(r.state.gap)
        r.pass(60_000)
        assertEquals(Stage.Finished, r.stage)
        assertEquals(3, r.project.filled.size)
        assertEquals(listOf(1, 1, 1), r.project.sections.map { it.takes.size })
    }

    @Test fun stopHoldsTheChain() = runTest {
        val r = Room(this, Guide(on = true, check = false, chain = true))
        r.open()
        r.session.film()
        r.pass(10_500)
        assertTrue(r.director.obey(Command(Order.STOP)))
        r.pass(40_000)
        assertEquals(Stage.Ready, r.stage)
        assertEquals("B", r.session.state.value.sectionId)
        assertEquals(1, r.project.filled.size)
        assertFalse("nothing left to stop", r.director.obey(Command(Order.STOP)))
    }

    @Test fun aBlankStartNeverChains() = runTest {
        val r = Room(this, Guide(on = true, check = false, chain = true), project = plan.copy(sections = emptyList()))
        r.open(blank = true)
        r.session.film(3)
        r.pass(60_000)
        assertEquals(1, r.project.sections.size)
    }

    @Test fun repeatSaysTheSectionAgain() = runTest {
        val r = Room(this, Guide(on = true, check = false), sight = Sight())
        r.open()
        r.pass(5_000)
        assertTrue(r.director.obey(Command(Order.REPEAT)))
        r.pass(2_500)
        assertEquals(2, r.finished.count { it is Line.Announce })
    }

    @Test fun lookingAwayIsSaidOnceAndOnlyWhenAsked() = runTest {
        listOf(true, false).forEach { wanted ->
            val r = Room(this, Guide(on = true, check = false, gaze = wanted)).apply { away = true }
            r.open()
            r.session.film()
            r.pass(3_000 + 4_000 + Session.RESERVE + 5_000)
            assertEquals(wanted, r.state.away)
            r.pass(10_000)
            assertEquals(if (wanted) 1 else 0, r.said.count { it == Line.Gaze })
        }
    }

    @Test fun aPhoneWithoutVoiceIsKnown() = runTest {
        val r = Room(this, Guide(on = true, check = false)).apply { able = false }
        r.open()
        r.pass(2_000)
        assertTrue(r.state.voiceless)
        assertNull(r.state.line)
    }

    @Test fun nobodyThereNothingSaid() = runTest {
        val r = Room(this, Guide(on = true, check = false), sight = good.copy(tilt = 9f))
        r.director.present = false
        r.open()
        r.pass(10_000)
        assertTrue(r.said.isEmpty())
    }
}
