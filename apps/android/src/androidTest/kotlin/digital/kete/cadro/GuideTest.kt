package digital.kete.cadro

import android.Manifest
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.test.rule.GrantPermissionRule
import digital.kete.cadro.domain.Project
import digital.kete.cadro.domain.SECOND
import digital.kete.cadro.domain.Section
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** The guide, the overlay and the takes, with the emulator's camera. */
class GuideTest {
    @get:Rule(order = 0) val allowed: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
    @get:Rule(order = 1) val app = AppRule()
    private val ui get() = app.compose
    private fun only(): Project = app.projects().single()
    private fun shown(id: Int) = app.text(id).let { ui.onAllNodesWithText(it).fetchSemanticsNodes().isNotEmpty() }
    private val plan = Project(title = "Plan", createdAt = 1, sections = listOf(Section(id = "a", name = "One", plannedMs = 2 * SECOND, tip = "Look at the camera"), Section(id = "b", name = "Two", plannedMs = 2 * SECOND, tip = "Slowly")))

    private fun film() {
        app.see(R.string.film_touch_here, 25)
        app.tap(R.string.film_touch_here)
    }

    @Test fun asksOnceChecksThenLetsFilm() {
        app.start(settings = { it.copy(countdown = 3, guideAsked = false, check = true, hints = true) }) { add(plan) }
        app.tap("Plan"); app.tap(R.string.video_film)
        app.see(R.string.guide_ask_title, 20); app.shot("ask")
        app.tap(R.string.guide_no)
        app.see(R.string.check_now, 20); app.shot("check")
        assertTrue(app.settings().guideAsked); assertFalse(app.settings().guide)
        // The emulator's light and position are its own: whatever is found, filming goes on.
        app.until(15) { shown(R.string.check_anyway) || shown(R.string.film_touch_here) }
        app.shot("checked")
        if (shown(R.string.check_anyway)) app.tap(R.string.check_anyway)
        app.see(R.string.film_touch_here, 10); Thread.sleep(1_500); app.shot("ready")
        app.tap(R.string.guide_silent); app.see(R.string.guide_chain); app.shot("guide-sheet")
        app.tap(R.string.done)
        app.tapIcon(R.string.film_leave)
        app.tap(R.string.video_film)
        app.see(R.string.check_now, 20)
        assertFalse(shown(R.string.guide_ask_title))
    }

    @Test fun aPlanChainsByItself() {
        app.start(settings = { it.copy(countdown = 3, guide = true, chain = true, gap = 5) }) { add(plan) }
        app.tap("Plan"); app.tap(R.string.video_film)
        app.see(R.string.film_touch_here, 25); Thread.sleep(700); app.shot("announce")
        film()
        app.see(R.string.between_wait, 40); app.shot("between")
        ui.waitUntil(60_000) { only().filled.size == 2 }
        assertEquals(listOf(1, 1), only().sections.map { it.takes.size })
    }

    @Test fun waitingHoldsTheChain() {
        app.start(settings = { it.copy(countdown = 3, chain = true, gap = 5) }) { add(plan) }
        app.tap("Plan"); app.tap(R.string.video_film)
        film()
        app.see(R.string.between_wait, 40); app.tap(R.string.between_wait)
        Thread.sleep(8_000)
        assertTrue(shown(R.string.film_touch_here))
        assertEquals(1, only().filled.size)
        app.tap(R.string.ghost); app.see(R.string.ghost_before); app.shot("overlay-pick")
        app.tap(R.string.ghost_before); app.see(R.string.ghost_place); app.shot("overlay")
        app.tap(R.string.ghost_ok); app.see(R.string.film_touch_here); app.shot("overlay-ready")
    }

    @Test fun everyTakeIsKeptComparedAndChosen() {
        app.start(settings = { it.copy(countdown = 3) }) { add(plan.copy(sections = plan.sections.take(1))) }
        app.tap("Plan"); app.tap(R.string.video_film)
        repeat(3) { n ->
            if (n == 0) film() // filming again starts by itself
            if (n == 0) app.see(R.string.film_kept, 30) else app.see(app.text(R.string.film_kept_n, n + 1), 30)
            if (n == 2) app.shot("kept") else ui.onAllNodesWithText(app.text(R.string.film_retake)).onFirst().performClick()
        }
        app.tapIcon(R.string.film_leave)
        ui.waitUntil(15_000) { only().sections[0].takes.size == 3 }
        val takes = only().sections[0].takes.map { it.id }
        assertEquals(takes[2], only().sections[0].takeId)
        app.see(app.text(R.string.take_of, 3, 3)); app.shot("video")
        ui.onAllNodes(hasText("One") and hasClickAction()).onFirst().performClick()
        app.tap(R.string.section_adjust); app.tap(app.text(R.string.take_of, 3, 3))
        app.see(R.string.takes_in_video); app.shot("takes")
        app.tap(app.text(R.string.take_n, 1)); app.see(R.string.takes_aside)
        assertEquals("looking is not choosing", takes[2], only().sections[0].takeId)
        app.tap(R.string.compare); app.see(R.string.compare_replay); Thread.sleep(1_500); app.shot("compare")
        app.tap(R.string.compare_choose)
        ui.waitUntil(5_000) { only().sections[0].takeId == takes[0] }
        app.tapIcon(R.string.back); app.see(R.string.takes_in_video)
        app.tap(app.text(R.string.take_n, 2)); app.see(R.string.takes_aside)
        app.tapIcon(R.string.take_delete)
        ui.waitUntil(5_000) { only().sections[0].takes.map { it.id } == listOf(takes[0], takes[2]) }
        assertEquals(takes[0], only().sections[0].takeId)
    }
}
